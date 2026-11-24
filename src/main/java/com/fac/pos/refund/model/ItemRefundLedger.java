package com.fac.pos.refund.model;

import com.fac.pos.pricing.model.CanonicalSaleQuote;
import com.fac.pos.pricing.model.QuoteAmountCalculator.Amounts;
import com.fac.pos.pricing.model.QuoteAmountCalculator.CurrencyUnit;
import com.fac.pos.pricing.model.QuoteAmountCalculator.TaxTreatment;
import com.fac.pos.sales.model.SaleLifecycle;
import com.fac.pos.sales.model.SplitTender;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

/**
 * Proposed item-aware refund model. A single monetary attempt covers a
 * selected set of original quote lines, using exactly one original tender.
 * No fiscal authority, stock change, durable admission or provider transport.
 */
public final class ItemRefundLedger {
    public record Selection(int lineIndex,int quantity) {
        public Selection {
            if(lineIndex<0 || quantity<1)throw conflict();
        }
    }
    public record Allocation(int lineIndex,int quantity,Amounts amounts) {}
    public record ItemAttempt(UUID refundId,List<Allocation> allocations,Amounts total) {
        public ItemAttempt { allocations=List.copyOf(allocations); }
    }

    private final CanonicalSaleQuote quote;
    private final RefundLedger monetary;
    private final List<ItemAttempt> items;

    private ItemRefundLedger(CanonicalSaleQuote quote,RefundLedger monetary,List<ItemAttempt> items) {
        this.quote=quote;
        this.monetary=monetary;
        this.items=List.copyOf(items);
    }

    public static ItemRefundLedger open(UUID saleId,CanonicalSaleQuote quote,SplitTender original,
            SaleLifecycle lifecycle,boolean openCase) {
        return new ItemRefundLedger(quote,RefundLedger.open(saleId,quote,original,lifecycle,openCase),List.of());
    }
    public RefundLedger monetary() {return monetary;}
    public List<ItemAttempt> itemAttempts() {return items;}

    /** Confirmed and outstanding quantities reserve capacity; verified decline releases it. */
    public int remainingQuantity(int lineIndex) {
        var line=originalLine(lineIndex);
        int used=0;
        for(int i=0;i<items.size();i++) {
            if(monetary.attempts().get(i).outcome()==RefundLedger.Outcome.DECLINED)continue;
            for(var a:items.get(i).allocations()) {
                if(a.lineIndex()==lineIndex)used=Math.addExact(used,a.quantity());
            }
        }
        return Math.subtractExact(line.quantity(),used);
    }

    public Amounts confirmedAmounts() {
        Amounts result=new Amounts(0,0,0);
        for(int i=0;i<items.size();i++) {
            if(monetary.attempts().get(i).outcome()==RefundLedger.Outcome.CONFIRMED)
                result=plus(result,items.get(i).total());
        }
        return result;
    }

    /** Server-derived amounts only: caller selects original line ordinal and quantity. */
    public ItemRefundLedger start(UUID refundId,UUID originalTenderId,CurrencyUnit currency,List<Selection> selections) {
        if(!quote.policy().currency().equals(currency) || monetary.hasOutstanding())throw conflict();
        var selected=List.copyOf(selections);
        if(selected.isEmpty() || selected.size()>quote.lines().size())throw conflict();
        var seen=new HashSet<Integer>();
        var allocations=new ArrayList<Allocation>();
        Amounts total=new Amounts(0,0,0);
        for(var s:selected.stream().sorted(Comparator.comparingInt(Selection::lineIndex)).toList()) {
            if(!seen.add(s.lineIndex()))throw conflict();
            var original=originalLine(s.lineIndex());
            int remaining=remainingQuantity(s.lineIndex());
            if(s.quantity()>remaining)throw conflict();
            int used=original.quantity()-remaining;
            var before=cumulative(s.lineIndex(),used);
            var after=cumulative(s.lineIndex(),Math.addExact(used,s.quantity()));
            var amount=new Amounts(Math.subtractExact(after.netMinor(),before.netMinor()),
                Math.subtractExact(after.taxMinor(),before.taxMinor()),
                Math.subtractExact(after.grossMinor(),before.grossMinor()));
            allocations.add(new Allocation(s.lineIndex(),s.quantity(),amount));
            total=plus(total,amount);
        }
        // Zero-value-only returns and multi-tender allocation are separate business policies.
        if(total.grossMinor()<=0)throw conflict();
        var next=monetary.start(refundId,originalTenderId,currency,total.grossMinor());
        var history=new ArrayList<>(items);
        history.add(new ItemAttempt(refundId,allocations,total));
        return new ItemRefundLedger(quote,next,history);
    }

    public ItemRefundLedger uncertain(UUID refundId) {
        return new ItemRefundLedger(quote,monetary.uncertain(refundId),items);
    }

    public ItemRefundLedger verify(UUID refundId,RefundLedger.Outcome outcome,CurrencyUnit currency,
            long observedMinor,UUID evidenceId) {
        return new ItemRefundLedger(quote,monetary.verify(refundId,outcome,currency,observedMinor,evidenceId),items);
    }

    private CanonicalSaleQuote.PricedLine originalLine(int index) {
        if(index<0 || index>=quote.lines().size())throw conflict();
        return quote.lines().get(index);
    }

    /**
     * Proposed cumulative allocation: base is original unit amount times returned quantity,
     * tax is floor(original rounded line tax * cumulative qty / sold qty). Full quantity
     * returns the exact stored line amounts, independent of partial refund partitioning.
     */
    private Amounts cumulative(int index,int quantity) {
        var line=originalLine(index);
        if(quantity<0 || quantity>line.quantity())throw conflict();
        var original=quote.calculated().lines().get(index);
        long tax=BigInteger.valueOf(original.taxMinor()).multiply(BigInteger.valueOf(quantity))
            .divide(BigInteger.valueOf(line.quantity())).longValueExact();
        long base=Math.multiplyExact(line.unitMinor(),(long)quantity);
        var amount=quote.policy().treatment()==TaxTreatment.INCLUDED
            ?new Amounts(Math.subtractExact(base,tax),tax,base)
            :new Amounts(base,tax,Math.addExact(base,tax));
        if(amount.netMinor()<0 || amount.netMinor()>original.netMinor() ||
                amount.taxMinor()<0 || amount.taxMinor()>original.taxMinor() ||
                amount.grossMinor()>original.grossMinor())throw conflict();
        return amount;
    }
    private static Amounts plus(Amounts a,Amounts b) {
        return new Amounts(Math.addExact(a.netMinor(),b.netMinor()),
            Math.addExact(a.taxMinor(),b.taxMinor()),Math.addExact(a.grossMinor(),b.grossMinor()));
    }
    private static IllegalStateException conflict() {
        return new IllegalStateException("Invalid proposed item refund allocation");
    }
}
