package com.fac.pos.sales.service;

import com.fac.pos.pricing.model.CanonicalQuoteDecoder;
import com.fac.pos.pricing.model.CanonicalSaleQuote;
import com.fac.pos.pricing.model.QuoteAmountCalculator.CurrencyUnit;
import com.fac.pos.reporting.model.DaySalesSummary;
import com.fac.pos.reporting.model.DayRefundSummary;
import com.fac.pos.sales.model.SaleLifecycle;
import com.fac.pos.sales.model.SplitTender;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Dormant internal bounded quote-bound cohort reader. Not an authorized API.
 * Existing journal readers lock reservations; a dedicated repeatable-read
 * transaction is intentionally not JDBC read-only. No writes are performed.
 */
final class DaySalesSnapshotReader {
    static final int MAX_SALES=200;
    enum CashBucket { COMPLETED, PENDING, RECONCILIATION }
    record CashKey(CurrencyUnit currency,CashBucket bucket) {}
    /** Gross receipt/change are recorded-only subtotals, not a drawer or net refund report. */
    record CashTotals(long recordedCount,long missingCount,long recordedAppliedMinor,
            long missingAppliedMinor,long recordedReceivedMinor,long recordedChangeMinor) {
        static CashTotals zero() { return new CashTotals(0,0,0,0,0,0); }
        CashTotals include(long applied,CashEvidence evidence) {
            if(evidence==null) return new CashTotals(recordedCount,Math.incrementExact(missingCount),
                recordedAppliedMinor,Math.addExact(missingAppliedMinor,applied),
                recordedReceivedMinor,recordedChangeMinor);
            if(evidence.applied()!=applied || applied<=0 || evidence.change()<0 ||
                    evidence.received()<applied || evidence.received()-applied!=evidence.change())
                throw new IllegalStateException("Inconsistent cash confirmation detail");
            return new CashTotals(Math.incrementExact(recordedCount),missingCount,
                Math.addExact(recordedAppliedMinor,applied),missingAppliedMinor,
                Math.addExact(recordedReceivedMinor,evidence.received()),
                Math.addExact(recordedChangeMinor,evidence.change()));
        }
        boolean detailComplete() { return missingCount==0; }
        long confirmedAppliedMinor() { return Math.addExact(recordedAppliedMinor,missingAppliedMinor); }
    }
    private record CashEvidence(UUID attempt,long received,long applied,long change) {}
    record Report(DaySalesSummary.Summary summary,long unboundReservationCount,
            DayRefundSummary.Summary refunds,Map<CashKey,CashTotals> cashFunding) {
        Report { cashFunding=Map.copyOf(cashFunding); }
        // Existing service fixtures and public V1/V2 responses stay unchanged.
        Report(DaySalesSummary.Summary summary,long unboundReservationCount) {
            this(summary,unboundReservationCount,null,Map.of());
        }
        Report(DaySalesSummary.Summary summary,long unboundReservationCount,DayRefundSummary.Summary refunds) {
            this(summary,unboundReservationCount,refunds,Map.of());
        }
    }
    private record Row(UUID sale, Instant reserved, UUID quoteId, UUID terminal, UUID actor,
            UUID draft, int draftVersion, Instant issued, Instant expires, String digest,
            byte[] document, boolean sealed, boolean openCase, boolean hasRefunds) {}
    private final NamedParameterJdbcTemplate sql;
    private final TransactionTemplate tx;
    private final SplitTenderJournal tender;
    private final SaleLifecycleJournal lifecycle;
    private final RefundJournal refunds;

    DaySalesSnapshotReader(NamedParameterJdbcTemplate sql,PlatformTransactionManager manager,Clock clock) {
        this.sql=Objects.requireNonNull(sql);
        tx=new TransactionTemplate(Objects.requireNonNull(manager));
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
        tx.setTimeout(15);
        tender=new SplitTenderJournal(sql,manager,clock);
        lifecycle=new SaleLifecycleJournal(sql,manager,clock);
        refunds=new RefundJournal(sql,manager,clock);
    }

    Report read(DaySalesSummary.Scope scope,DaySalesSummary.Window window) {
        return read(scope,window,false);
    }

    /** Optional V3 projection: same transaction, never needed by V1/V2. */
    Report readWithCash(DaySalesSummary.Scope scope,DaySalesSummary.Window window) {
        return read(scope,window,true);
    }

    private Report read(DaySalesSummary.Scope scope,DaySalesSummary.Window window,boolean withCash) {
        Objects.requireNonNull(scope);
        Objects.requireNonNull(window);
        return Objects.requireNonNull(tx.execute(status->{
            Instant asOf=Objects.requireNonNull(sql.getJdbcTemplate().queryForObject(
                "SELECT transaction_timestamp()",Timestamp.class)).toInstant();
            var p=new MapSqlParameterSource().addValue("merchant",scope.merchantId())
                .addValue("store",scope.storeId()).addValue("start",Timestamp.from(window.start()))
                .addValue("end",Timestamp.from(window.endExclusive()));
            Long unbound=sql.queryForObject("""
                SELECT count(*) FROM pos_sale_idempotency_keys k
                WHERE k.merchant_id=:merchant AND k.store_id=:store
                  AND k.created_at>=:start AND k.created_at<:end
                  AND NOT EXISTS (SELECT 1 FROM pos_sale_quote_bindings b WHERE b.sale_key_id=k.id)
                """,p,Long.class);
            var rows=sql.query("""
                SELECT k.id AS sale_id,k.created_at AS reserved_at,b.quote_id,k.terminal_id,
                    k.created_by_user_id,q.draft_id,q.draft_version,q.issued_at,q.expires_at,
                    k.payload_sha256,q.canonical_document,
                    EXISTS (SELECT 1 FROM pos_sale_funding_seals s WHERE s.sale_key_id=k.id) AS sealed,
                    EXISTS (SELECT 1 FROM pos_sale_reconciliation_cases c
                       WHERE c.merchant_id=k.merchant_id AND c.sale_key_id=k.id AND c.status='OPEN') AS open_case,
                    EXISTS (SELECT 1 FROM pos_refund_events f WHERE f.merchant_id=k.merchant_id AND f.sale_key_id=k.id) AS has_refunds
                FROM pos_sale_idempotency_keys k
                JOIN pos_sale_quote_bindings b ON b.sale_key_id=k.id
                  AND b.merchant_id=k.merchant_id AND b.store_id=k.store_id AND b.terminal_id=k.terminal_id
                  AND b.actor_user_id=k.created_by_user_id AND b.document_sha256=k.payload_sha256
                JOIN pos_sale_quotes q ON q.id=b.quote_id AND q.merchant_id=b.merchant_id
                  AND q.store_id=b.store_id AND q.terminal_id=b.terminal_id
                  AND q.actor_user_id=b.actor_user_id AND q.document_sha256=b.document_sha256
                WHERE k.merchant_id=:merchant AND k.store_id=:store
                  AND k.created_at>=:start AND k.created_at<:end
                ORDER BY k.created_at,k.id LIMIT 201
                """,p,(rs,n)->new Row(rs.getObject("sale_id",UUID.class),
                    rs.getTimestamp("reserved_at").toInstant(),rs.getObject("quote_id",UUID.class),
                    rs.getObject("terminal_id",UUID.class),rs.getObject("created_by_user_id",UUID.class),
                    rs.getObject("draft_id",UUID.class),rs.getInt("draft_version"),
                    rs.getTimestamp("issued_at").toInstant(),rs.getTimestamp("expires_at").toInstant(),
                    rs.getString("payload_sha256"),rs.getBytes("canonical_document"),
                    rs.getBoolean("sealed"),rs.getBoolean("open_case"),rs.getBoolean("has_refunds")));
            if(unbound==null || rows.size()>MAX_SALES) throw new IllegalStateException("Report cohort limit or integrity conflict");
            var sales=new ArrayList<DayRefundSummary.Entry>(rows.size());
            var cashFunding=new HashMap<CashKey,CashTotals>();
            for(var row:rows) {
                var quote=CanonicalQuoteDecoder.decode(row.document(),row.digest());
                var expectedScope=new CanonicalSaleQuote.Scope(scope.merchantId(),scope.storeId(),row.terminal(),row.actor());
                if(!quote.quoteId().equals(row.quoteId()) || !quote.scope().equals(expectedScope)
                        || !quote.draft().equals(new CanonicalSaleQuote.DraftRef(row.draft(),row.draftVersion()))
                        || !quote.issuedAt().equals(row.issued()) || !quote.expiresAt().equals(row.expires()))
                    throw new IllegalStateException("Archived quote metadata mismatch");
                var funding=tender.read(quote,row.sale()).funding();
                var state=row.sealed()?lifecycle.read(new SaleLifecycleJournal.Scope(
                    scope.merchantId(),scope.storeId(),row.terminal(),row.sale())).state():SaleLifecycle.initial();
                var sale=new DaySalesSummary.Sale(row.sale(),row.reserved(),quote,funding,state,row.openCase());
                if(withCash) includeCashFunding(sale,cashFunding);
                var refund=row.hasRefunds()?refunds.read(quote,row.sale()):null;
                if(refund!=null && refund.version()==0)throw new IllegalStateException("Missing refund history");
                sales.add(new DayRefundSummary.Entry(sale,refund==null?null:refund.ledger(),
                    refund!=null && refund.reviewRequired()));
            }
            var projection=DayRefundSummary.calculate(scope,window,asOf,sales);
            return new Report(projection.original(),unbound,projection,cashFunding);
        }));
    }
    /** Read the V61 detail in the same scoped repeatable-read snapshot as the tender history. */
    private void includeCashFunding(DaySalesSummary.Sale sale,Map<CashKey,CashTotals> totals) {
        var q=sale.quote();
        var s=q.scope();
        var p=new MapSqlParameterSource().addValue("merchant",s.merchantId())
            .addValue("store",s.storeId()).addValue("terminal",s.terminalId())
            .addValue("actor",s.actorId()).addValue("sale",sale.saleKeyId()).addValue("quote",q.quoteId());
        var details=sql.query("""
            SELECT attempt_id,received_minor,applied_minor,change_minor
            FROM pos_sale_cash_confirmation_details
            WHERE merchant_id=:merchant AND store_id=:store AND terminal_id=:terminal
              AND actor_user_id=:actor AND sale_key_id=:sale AND quote_id=:quote
            LIMIT 21
            """,p,(rs,n)->new CashEvidence(rs.getObject("attempt_id",UUID.class),
                rs.getLong("received_minor"),rs.getLong("applied_minor"),rs.getLong("change_minor")));
        var byAttempt=new HashMap<UUID,CashEvidence>();
        for(var detail:details) {
            if(byAttempt.put(detail.attempt(),detail)!=null)
                throw new IllegalStateException("Duplicate cash detail");
        }
        if(details.size()>20) throw new IllegalStateException("Cash detail limit exceeded");
        var funding=sale.tender();
        boolean reconcile=sale.openCase() || funding.reconciliationRequired()
            || sale.lifecycle().phase()==SaleLifecycle.Phase.RECONCILIATION_REQUIRED;
        var bucket=reconcile?CashBucket.RECONCILIATION:
            sale.lifecycle().phase()==SaleLifecycle.Phase.COMPLETE?CashBucket.COMPLETED:CashBucket.PENDING;
        var key=new CashKey(funding.currency(),bucket);
        long confirmed=0;
        for(var attempt:funding.attempts()) {
            if(attempt.outcome()!=SplitTender.Outcome.CONFIRMED) continue;
            confirmed=Math.addExact(confirmed,attempt.requestedMinor());
            if(attempt.method()!=SplitTender.Method.CASH) continue;
            var detail=byAttempt.remove(attempt.id());
            if(detail!=null && detail.change()>0 && confirmed!=funding.totalMinor())
                throw new IllegalStateException("Change before full funding");
            totals.compute(key,(k,prior)->(prior==null?CashTotals.zero():prior)
                .include(attempt.requestedMinor(),detail));
        }
        if(!byAttempt.isEmpty()) throw new IllegalStateException("Unmatched cash confirmation detail");
    }
}
