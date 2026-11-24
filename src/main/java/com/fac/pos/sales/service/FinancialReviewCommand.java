package com.fac.pos.sales.service;

import com.fac.pos.refund.model.ItemRefundLedger;
import java.util.ArrayList;
import java.util.UUID;

/** Reconstruct only the existing exact canonical action grammar. */
final class FinancialReviewCommand {
    private FinancialReviewCommand() {}
    static FinancialActionApproval.Action decode(String raw) {
        if(raw==null || raw.length()>16384)throw invalid();
        try {
            String[] p=raw.split(":",-1);
            FinancialActionApproval.Action action;
            if(p.length==3 && p[0].equals("LOCAL_CANCEL")) {
                action=new FinancialActionApproval.Cancel(UUID.fromString(p[1]),Integer.parseInt(p[2]));
            } else if(p.length>=6 && p.length<=505 && p[0].equals("ITEM_REFUND")) {
                var selections=new ArrayList<ItemRefundLedger.Selection>();
                for(int i=5;i<p.length;i++){
                    String[] pair=p[i].split(",",-1);
                    if(pair.length!=2)throw invalid();
                    selections.add(new ItemRefundLedger.Selection(Integer.parseInt(pair[0]),Integer.parseInt(pair[1])));
                }
                action=new FinancialActionApproval.ItemRefund(UUID.fromString(p[1]),Integer.parseInt(p[2]),
                    UUID.fromString(p[3]),UUID.fromString(p[4]),selections);
            } else throw invalid();
            if(!action.canonical().equals(raw))throw invalid();
            return action;
        } catch(RuntimeException e){throw invalid();}
    }
    private static IllegalStateException invalid(){return new IllegalStateException("Invalid stored financial action");}
}
