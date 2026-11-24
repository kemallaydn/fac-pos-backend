package com.fac.pos.sales.service;

import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.pricing.model.CanonicalSaleQuote;
import com.fac.pos.refund.model.ItemRefundLedger;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** Internal proposed two-person gate. Both caller identities must originate
 * from independently authenticated server principals. Not a bean or public API.
 * Approval records an internal intent only; never permits provider dispatch.
 */
final class FinancialActionApproval {
    sealed interface Action permits Cancel,ItemRefund {
        String kind();
        String canonical();
    }
    record Cancel(UUID cancellationId,int expectedVersion) implements Action {
        Cancel {
            Objects.requireNonNull(cancellationId);
            if(expectedVersion<0 || expectedVersion>60)throw conflict();
        }
        public String kind(){return "LOCAL_CANCEL";}
        public String canonical(){return kind()+":"+cancellationId+":"+expectedVersion;}
    }
    record ItemRefund(UUID eventId,int expectedVersion,UUID refundId,UUID tenderId,
            List<ItemRefundLedger.Selection> selections) implements Action {
        ItemRefund {
            // Reuse the journal's canonical selection validation.
            selections=new RefundJournal.ItemStart(eventId,expectedVersion,new UUID(0,0),
                refundId,tenderId,selections).selections();
        }
        public String kind(){return "ITEM_REFUND";}
        public String canonical(){
            var b=new StringBuilder(kind()).append(':').append(eventId).append(':').append(expectedVersion)
                .append(':').append(refundId).append(':').append(tenderId);
            for(var s:selections)b.append(':').append(s.lineIndex()).append(',').append(s.quantity());
            return b.toString();
        }
    }
    record Requested(UUID requestId,Instant expiresAt,boolean duplicate) {}
    record Approved(UUID requestId,boolean duplicate) {}
    private record Request(UUID requester,String kind,String digest,Instant expires) {}
    private final NamedParameterJdbcTemplate sql;
    private final PosAuthorizationService auth;
    private final TransactionTemplate tx;
    private final SplitTenderJournal tender;
    private final LocalSaleCancellation cancellation;
    private final RefundJournal refunds;
    private final SaleLifecycleJournal lifecycle;
    private final Clock clock;

    FinancialActionApproval(NamedParameterJdbcTemplate sql,PlatformTransactionManager manager,
            PosAuthorizationService auth,Clock clock) {
        this.sql=Objects.requireNonNull(sql);this.auth=Objects.requireNonNull(auth);
        this.clock=Objects.requireNonNull(clock);
        tx=new TransactionTemplate(Objects.requireNonNull(manager));
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        tender=new SplitTenderJournal(sql,manager,clock);
        cancellation=new LocalSaleCancellation(sql,manager,clock);
        refunds=new RefundJournal(sql,manager,clock);
        lifecycle=new SaleLifecycleJournal(sql,manager,clock);
    }

    Requested request(String verifiedIdentity,CanonicalSaleQuote quote,UUID sale,UUID requestId,Action action) {
        Objects.requireNonNull(action);Objects.requireNonNull(requestId);
        return Objects.requireNonNull(tx.execute(status->{
            var actor=authorize(verifiedIdentity,quote,false);
            var funding=tender.read(quote,sale); // lock and verify bound quote
            var p=params(quote,sale,requestId,action);
            var stored=read(p);
            if(stored!=null) {
                requireExact(stored,action,p);
                if(!stored.requester().equals(actor.userId()))throw denied();
                return new Requested(requestId,stored.expires(),true);
            }
            var preview=preview(quote,sale,action,funding,p);
            var now=clock.instant().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
            var expiry=now.plusSeconds(300);
            if(sql.update("""
                INSERT INTO pos_financial_action_requests
                    (id,merchant_id,store_id,terminal_id,original_actor_id,sale_key_id,quote_id,
                     requester_id,action_kind,command_sha256,requested_at,expires_at)
                VALUES (:request,:merchant,:store,:terminal,:originalActor,:sale,:quote,:requester,
                    :kind,:digest,:at,:expires)
                """,p.addValue("requester",actor.userId()).addValue("at",Timestamp.from(now))
                    .addValue("expires",Timestamp.from(expiry)))!=1)throw conflict();
            if(sql.update("""
                INSERT INTO pos_financial_action_review_details
                    (request_id,canonical_action,currency,minor_digits,amount_minor,line_count,quantity)
                VALUES (:request,:action,:currency,:digits,:amount,:lines,:quantity)
                """,p.addValue("action",action.canonical()).addValue("currency",preview.currency())
                    .addValue("digits",preview.digits()).addValue("amount",preview.amount())
                    .addValue("lines",preview.lines()).addValue("quantity",preview.quantity()))!=1)throw conflict();
            audit(p,actor.userId(),"FINANCIAL_ACTION_REQUESTED",now);
            return new Requested(requestId,expiry,false);
        }));
    }

    Approved approve(String verifiedApproverIdentity,CanonicalSaleQuote quote,UUID sale,UUID requestId,Action action) {
        Objects.requireNonNull(action);Objects.requireNonNull(requestId);
        return Objects.requireNonNull(tx.execute(status->{
            var approver=authorize(verifiedApproverIdentity,quote,true);
            var funding=tender.read(quote,sale);
            var p=params(quote,sale,requestId,action);
            var stored=read(p);
            if(stored==null)throw conflict();
            requireExact(stored,action,p);
            if(stored.requester().equals(approver.userId()))throw denied();
            if(sql.queryForObject("SELECT count(*) FROM pos_financial_action_rejections WHERE request_id=:request",p,Integer.class)!=0)
                throw conflict();
            var existing=sql.query("""
                SELECT approver_id FROM pos_financial_action_approvals WHERE request_id=:request
                """,p,(rs,n)->rs.getObject("approver_id",UUID.class));
            if(!existing.isEmpty()) {
                if(existing.size()!=1 || !existing.getFirst().equals(approver.userId()))throw denied();
                return new Approved(requestId,true);
            }
            var now=clock.instant().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
            if(!now.isBefore(stored.expires()) || now.isBefore(stored.expires().minusSeconds(300)))throw conflict();
            // Resolve requester from durable server identity mapping, never from
            // approver input; recheck current POS and terminal permissions.
            var identities=sql.query("""
                SELECT identity_id FROM pos_users WHERE id=:requester AND active=true
                """,p.addValue("requester",stored.requester()),(rs,n)->rs.getString("identity_id"));
            if(identities.size()!=1 ||
                    !authorize(identities.getFirst(),quote,false).userId().equals(stored.requester()))throw denied();
            var expected=preview(quote,sale,action,funding,p);
            var details=sql.query("""
                SELECT canonical_action,currency,minor_digits,amount_minor,line_count,quantity
                FROM pos_financial_action_review_details WHERE request_id=:request
                """,p,(rs,n)->new Preview(rs.getString("canonical_action"),rs.getString("currency"),
                    rs.getInt("minor_digits"),rs.getLong("amount_minor"),rs.getInt("line_count"),rs.getInt("quantity")));
            if(details.size()!=1 || !details.getFirst().equals(expected))throw conflict();
            boolean duplicate=switch(action) {
                case Cancel c -> cancellation.cancel(quote,sale,c.cancellationId(),approver.userId(),c.expectedVersion()).duplicate();
                case ItemRefund i -> refunds.startItems(quote,sale,new RefundJournal.ItemStart(i.eventId(),
                    i.expectedVersion(),approver.userId(),i.refundId(),i.tenderId(),i.selections())).duplicate();
            };
            // A different approval cannot claim an already executed action.
            if(duplicate)throw conflict();
            if(sql.update("""
                INSERT INTO pos_financial_action_approvals (request_id,requester_id,approver_id,approved_at)
                VALUES (:request,:requester,:approver,:at)
                """,p.addValue("approver",approver.userId()).addValue("at",Timestamp.from(now)))!=1)throw conflict();
            audit(p,approver.userId(),"FINANCIAL_ACTION_APPROVED",now);
            return new Approved(requestId,false);
        }));
    }

    private record Preview(String action,String currency,int digits,long amount,int lines,int quantity) {}
    private Preview preview(CanonicalSaleQuote quote,UUID sale,Action action,
            SplitTenderJournal.Snapshot funding,MapSqlParameterSource p) {
        var unit=quote.policy().currency();
        Integer open=sql.queryForObject("""
            SELECT count(*) FROM pos_sale_reconciliation_cases
            WHERE merchant_id=:merchant AND sale_key_id=:sale AND status='OPEN'
            """,p,Integer.class);
        if(open==null || open!=0)throw conflict();
        return switch(action) {
            case Cancel c -> {
                if(c.expectedVersion()!=funding.version() || funding.funding().confirmedMinor()!=0 ||
                        funding.funding().hasOutstanding())throw conflict();
                yield new Preview(action.canonical(),unit.code(),unit.minorDigits(),0,0,0);
            }
            case ItemRefund i -> {
                var snapshot=refunds.read(quote,sale);
                if(snapshot.version()!=i.expectedVersion() || snapshot.reviewRequired())throw conflict();
                var items=snapshot.itemLedger();
                if(items==null) {
                    if(snapshot.version()!=0)throw conflict();
                    var q=quote.scope();
                    var state=lifecycle.read(new SaleLifecycleJournal.Scope(q.merchantId(),q.storeId(),q.terminalId(),sale)).state();
                    items=ItemRefundLedger.open(sale,quote,funding.funding(),state,false);
                }
                var proposed=items.start(i.refundId(),i.tenderId(),unit,i.selections()).itemAttempts().getLast();
                int quantity=proposed.allocations().stream().mapToInt(ItemRefundLedger.Allocation::quantity)
                    .reduce(0,Math::addExact);
                yield new Preview(action.canonical(),unit.code(),unit.minorDigits(),
                    proposed.total().grossMinor(),proposed.allocations().size(),quantity);
            }
        };
    }

    private PosAuthorizationService.AuthorizedStore authorize(String identity,CanonicalSaleQuote quote,boolean approving) {
        var q=quote.scope();
        var role=auth.requireStorePermission(identity,q.merchantId(),q.storeId(),PosPermission.REFUND);
        var terminal=auth.requireActiveTerminalForSale(identity,q.merchantId(),q.storeId(),q.terminalId());
        if(role==null || !role.equals(terminal) || !q.merchantId().equals(role.merchantId()) ||
                !q.storeId().equals(role.storeId()) ||
                (approving?role.role()!=MerchantRole.OWNER:
                    role.role()!=MerchantRole.OWNER && role.role()!=MerchantRole.MANAGER))throw denied();
        return role;
    }
    private Request read(MapSqlParameterSource p) {
        var rows=sql.query("""
            SELECT requester_id,action_kind,command_sha256,expires_at FROM pos_financial_action_requests
            WHERE id=:request AND merchant_id=:merchant AND store_id=:store AND terminal_id=:terminal
              AND sale_key_id=:sale AND quote_id=:quote AND original_actor_id=:originalActor
            FOR UPDATE
            """,p,(rs,n)->new Request(rs.getObject("requester_id",UUID.class),rs.getString("action_kind"),
                rs.getString("command_sha256"),rs.getTimestamp("expires_at").toInstant()));
        if(rows.size()>1)throw conflict();
        return rows.isEmpty()?null:rows.getFirst();
    }
    private static void requireExact(Request stored,Action action,MapSqlParameterSource p) {
        if(!stored.kind().equals(action.kind()) || !stored.digest().equals(p.getValue("digest")))throw conflict();
    }
    private static MapSqlParameterSource params(CanonicalSaleQuote quote,UUID sale,UUID request,Action action) {
        Objects.requireNonNull(sale);
        var q=quote.scope();
        String digest=commandDigest(sale,quote,action);
        return new MapSqlParameterSource().addValue("merchant",q.merchantId()).addValue("store",q.storeId())
            .addValue("terminal",q.terminalId()).addValue("originalActor",q.actorId())
            .addValue("sale",sale).addValue("quote",quote.quoteId()).addValue("request",request)
            .addValue("kind",action.kind()).addValue("digest",digest);
    }
    static String commandDigest(UUID sale,CanonicalSaleQuote quote,Action action) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(
                ("FAC-POS-FINANCIAL-APPROVAL-V1:"+sale+":"+quote.sha256()+":"+action.canonical())
                    .getBytes(StandardCharsets.UTF_8)));
        } catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
    private void audit(MapSqlParameterSource p,UUID actor,String action,Instant now) {
        if(sql.update("""
            INSERT INTO pos_audit_events(id,merchant_id,store_id,terminal_id,actor_user_id,
                action,subject_id,approval_reference,created_at)
            VALUES (:audit,:merchant,:store,:terminal,:auditActor,:auditAction,:sale,:reference,:auditAt)
            """,p.addValue("audit",UUID.randomUUID()).addValue("auditActor",actor).addValue("auditAction",action)
                .addValue("reference",p.getValue("request").toString()).addValue("auditAt",Timestamp.from(now)))!=1)
            throw conflict();
    }
    private static AccessDeniedException denied(){return new AccessDeniedException("Financial action denied");}
    private static IllegalStateException conflict(){return new IllegalStateException("Financial approval conflict");}
}
