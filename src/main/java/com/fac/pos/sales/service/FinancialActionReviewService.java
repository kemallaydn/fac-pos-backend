package com.fac.pos.sales.service;

import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import java.time.Instant;
import com.fac.pos.pricing.model.CanonicalQuoteDecoder;
import com.fac.pos.pricing.model.CanonicalSaleQuote;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/** Read-only pending request previews, never approval or provider authority. */
@Service
public class FinancialActionReviewService {
    private final PosAuthorizationService auth;
    private final NamedParameterJdbcTemplate sql;
    private final boolean enabled;
    private final boolean rejectEnabled;
    @Autowired
    public FinancialActionReviewService(PosAuthorizationService auth,NamedParameterJdbcTemplate sql,
            @Value("${fac.pos.sales.financial-review-enabled:false}") boolean enabled,
            @Value("${fac.pos.sales.financial-reject-enabled:false}") boolean rejectEnabled) {
        this.auth=auth;this.sql=sql;this.enabled=enabled;this.rejectEnabled=rejectEnabled;
    }
    FinancialActionReviewService(PosAuthorizationService auth,NamedParameterJdbcTemplate sql,boolean enabled) {
        this(auth,sql,enabled,false);
    }
    public Page list(String identity,UUID merchant,UUID store,int page,int limit) {
        if(!enabled)throw denied();
        if(merchant==null || store==null || page<0 || page>1000 || limit<1 || limit>50)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid financial review page");
        var actor=authorize(identity,merchant,store);
        var p=new MapSqlParameterSource().addValue("merchant",merchant).addValue("store",store)
            .addValue("actor",actor.userId()).addValue("offset",page*limit).addValue("limit",limit+1);
        var rows=sql.query("""
            SELECT r.id,r.action_kind,r.requested_at,r.expires_at,d.currency,d.minor_digits,
                d.amount_minor,d.line_count,d.quantity
            FROM pos_financial_action_requests r
            JOIN pos_financial_action_review_details d ON d.request_id=r.id
            WHERE r.merchant_id=:merchant AND r.store_id=:store AND r.requester_id<>:actor
              AND r.requested_at<=statement_timestamp() AND r.expires_at>statement_timestamp()
              AND NOT EXISTS (SELECT 1 FROM pos_financial_action_approvals a WHERE a.request_id=r.id)
              AND NOT EXISTS (SELECT 1 FROM pos_financial_action_rejections x WHERE x.request_id=r.id)
            ORDER BY r.requested_at DESC,r.id DESC OFFSET :offset LIMIT :limit
            """,p,(rs,n)->new Entry(rs.getObject("id",UUID.class),Kind.valueOf(rs.getString("action_kind")),
                rs.getTimestamp("requested_at").toInstant(),rs.getTimestamp("expires_at").toInstant(),
                rs.getString("currency"),rs.getInt("minor_digits"),Long.toString(rs.getLong("amount_minor")),
                rs.getInt("line_count"),rs.getInt("quantity")));
        if(!actor.equals(authorize(identity,merchant,store)))throw denied();
        return new Page(merchant,store,page,page<1000 && rows.size()>limit,rows.stream().limit(limit).toList());
    }
    private record Stored(Entry entry,UUID sale,UUID terminal,UUID originalActor,UUID quoteId,
            UUID requester,String digest,String action,String quoteDigest,byte[] document,Instant now,
            boolean approved,UUID rejector) {}
    public record Line(int lineIndex,String barcode,String stockCode,int soldQuantity,int requestedQuantity) {}
    public record Detail(UUID merchantId,UUID storeId,Entry preview,List<Line> lines) {
        public Detail {lines=List.copyOf(lines);}
    }
    public record Rejected(UUID requestId,boolean duplicate) {}

    public enum DecisionState {PENDING, EXPIRED, APPROVED, REJECTED}
    public record DecisionStatus(UUID merchantId,UUID storeId,UUID requestId,DecisionState state) {}

    /** Local decision journal only; APPROVED is never proof of payment or completed refund. */
    public DecisionStatus decisionStatus(String identity,UUID merchant,UUID store,UUID requestId) {
        if(!enabled)throw denied();
        var actor=authorize(identity,merchant,store);
        var row=load(parameters(merchant,store,requestId,actor.userId()));
        render(merchant,store,row);
        if((row.approved() && row.rejector()!=null) || row.now().isBefore(row.entry().requestedAt()))
            throw unavailable();
        var state=row.approved()?DecisionState.APPROVED:row.rejector()!=null?DecisionState.REJECTED:
            !row.now().isBefore(row.entry().expiresAt())?DecisionState.EXPIRED:DecisionState.PENDING;
        if(!actor.equals(authorize(identity,merchant,store)))throw denied();
        return new DecisionStatus(merchant,store,requestId,state);
    }

    public record HistoryEntry(UUID requestId,Kind kind,Instant requestedAt,DecisionState state) {}
    public record HistoryPage(UUID merchantId,UUID storeId,int page,boolean hasNext,List<HistoryEntry> entries) {
        public HistoryPage {entries=List.copyOf(entries);}
    }

    /** Bounded local journal metadata, not a current eligibility or provider status check. */
    public HistoryPage history(String identity,UUID merchant,UUID store,int page,int limit) {
        if(!enabled)throw denied();
        if(merchant==null || store==null || page<0 || page>1000 || limit<1 || limit>50)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid financial history page");
        var actor=authorize(identity,merchant,store);
        var p=new MapSqlParameterSource().addValue("merchant",merchant).addValue("store",store)
            .addValue("actor",actor.userId()).addValue("offset",page*limit).addValue("limit",limit+1);
        var rows=sql.query("""
            SELECT r.id,r.action_kind,r.requested_at,r.expires_at,statement_timestamp() AS observed_at,
                a.request_id IS NOT NULL AS approved,x.request_id IS NOT NULL AS rejected
            FROM pos_financial_action_requests r
            JOIN pos_financial_action_review_details d ON d.request_id=r.id
            LEFT JOIN pos_financial_action_approvals a ON a.request_id=r.id
            LEFT JOIN pos_financial_action_rejections x ON x.request_id=r.id
            WHERE r.merchant_id=:merchant AND r.store_id=:store AND r.requester_id<>:actor
                AND r.requested_at<=statement_timestamp()
            ORDER BY r.requested_at DESC,r.id DESC OFFSET :offset LIMIT :limit
            """,p,(rs,n)->{
                var requested=rs.getTimestamp("requested_at").toInstant();
                var expires=rs.getTimestamp("expires_at").toInstant();
                var now=rs.getTimestamp("observed_at").toInstant();
                boolean approved=rs.getBoolean("approved"),rejected=rs.getBoolean("rejected");
                if((approved && rejected) || !expires.isAfter(requested))throw unavailable();
                var state=approved?DecisionState.APPROVED:rejected?DecisionState.REJECTED:
                    !now.isBefore(expires)?DecisionState.EXPIRED:DecisionState.PENDING;
                return new HistoryEntry(rs.getObject("id",UUID.class),Kind.valueOf(rs.getString("action_kind")),requested,state);
            });
        if(!actor.equals(authorize(identity,merchant,store)))throw denied();
        return new HistoryPage(merchant,store,page,page<1000 && rows.size()>limit,rows.stream().limit(limit).toList());
    }

    public Detail detail(String identity,UUID merchant,UUID store,UUID requestId) {
        if(!enabled)throw denied();
        var actor=authorize(identity,merchant,store);
        var p=parameters(merchant,store,requestId,actor.userId());
        var row=load(p);
        requirePending(row);
        var result=render(merchant,store,row);
        if(!actor.equals(authorize(identity,merchant,store)))throw denied();
        return result;
    }

    @Transactional
    public Rejected reject(String identity,UUID merchant,UUID store,UUID requestId) {
        if(!enabled || !rejectEnabled)throw denied();
        var actor=authorize(identity,merchant,store);
        var p=parameters(merchant,store,requestId,actor.userId());
        var locked=sql.query("""
            SELECT id FROM pos_financial_action_requests
            WHERE id=:request AND merchant_id=:merchant AND store_id=:store AND requester_id<>:actor
            FOR UPDATE
            """,p,(rs,n)->rs.getObject("id",UUID.class));
        if(locked.size()!=1 || !requestId.equals(locked.getFirst()))throw missing();
        var row=load(p);
        if(row.approved())throw unavailable();
        if(row.rejector()!=null) {
            if(!row.rejector().equals(actor.userId()))throw unavailable();
            render(merchant,store,row);
            if(!actor.equals(authorize(identity,merchant,store)))throw denied();
            return new Rejected(requestId,true);
        }
        requirePending(row);
        render(merchant,store,row); // validate archived identities and exact command before decision
        if(!actor.equals(authorize(identity,merchant,store)))throw denied();
        if(sql.update("""
            INSERT INTO pos_financial_action_rejections(request_id,requester_id,rejector_id,rejected_at)
            VALUES (:request,:requester,:actor,:at)
            """,p.addValue("requester",row.requester()).addValue("at",java.sql.Timestamp.from(row.now())))!=1)
            throw unavailable();
        if(sql.update("""
            INSERT INTO pos_audit_events(id,merchant_id,store_id,terminal_id,actor_user_id,
                action,subject_id,approval_reference,created_at)
            VALUES (:audit,:merchant,:store,:terminal,:actor,'FINANCIAL_ACTION_REJECTED',:sale,:reference,:at)
            """,p.addValue("audit",UUID.randomUUID()).addValue("terminal",row.terminal())
                .addValue("sale",row.sale()).addValue("reference",requestId.toString()))!=1)throw unavailable();
        return new Rejected(requestId,false);
    }
    private MapSqlParameterSource parameters(UUID merchant,UUID store,UUID request,UUID actor) {
        if(merchant==null || store==null || request==null)throw missing();
        return new MapSqlParameterSource().addValue("merchant",merchant).addValue("store",store)
            .addValue("request",request).addValue("actor",actor);
    }
    private Stored load(MapSqlParameterSource p) {
        var rows=sql.query("""
            SELECT r.id,r.action_kind,r.requested_at,r.expires_at,d.currency,d.minor_digits,d.amount_minor,
                d.line_count,d.quantity,r.sale_key_id,r.terminal_id,r.original_actor_id,r.quote_id,
                r.requester_id,r.command_sha256,d.canonical_action,q.document_sha256,q.canonical_document,
                statement_timestamp() AS observed_at,a.request_id IS NOT NULL AS approved,x.rejector_id
            FROM pos_financial_action_requests r
            JOIN pos_financial_action_review_details d ON d.request_id=r.id
            JOIN pos_sale_quote_bindings b ON b.sale_key_id=r.sale_key_id AND b.quote_id=r.quote_id
                AND b.merchant_id=r.merchant_id AND b.store_id=r.store_id AND b.terminal_id=r.terminal_id
                AND b.actor_user_id=r.original_actor_id
            JOIN pos_sale_quotes q ON q.id=b.quote_id AND q.document_sha256=b.document_sha256
            LEFT JOIN pos_financial_action_approvals a ON a.request_id=r.id
            LEFT JOIN pos_financial_action_rejections x ON x.request_id=r.id
            WHERE r.id=:request AND r.merchant_id=:merchant AND r.store_id=:store AND r.requester_id<>:actor
            """,p,(rs,n)->new Stored(new Entry(rs.getObject("id",UUID.class),Kind.valueOf(rs.getString("action_kind")),
                rs.getTimestamp("requested_at").toInstant(),rs.getTimestamp("expires_at").toInstant(),
                rs.getString("currency"),rs.getInt("minor_digits"),Long.toString(rs.getLong("amount_minor")),
                rs.getInt("line_count"),rs.getInt("quantity")),rs.getObject("sale_key_id",UUID.class),
                rs.getObject("terminal_id",UUID.class),rs.getObject("original_actor_id",UUID.class),
                rs.getObject("quote_id",UUID.class),rs.getObject("requester_id",UUID.class),rs.getString("command_sha256"),
                rs.getString("canonical_action"),rs.getString("document_sha256"),rs.getBytes("canonical_document"),
                rs.getTimestamp("observed_at").toInstant(),rs.getBoolean("approved"),rs.getObject("rejector_id",UUID.class)));
        if(rows.size()!=1)throw missing();
        var stored=rows.getFirst();
        if(!p.getValue("request").equals(stored.entry().requestId()) || stored.requester()==null
                || p.getValue("actor").equals(stored.requester()))throw unavailable();
        return stored;
    }
    private static void requirePending(Stored row) {
        if(row.approved() || row.rejector()!=null || row.now().isBefore(row.entry().requestedAt()) ||
            !row.now().isBefore(row.entry().expiresAt()))throw unavailable();
    }
    private static Detail render(UUID merchant,UUID store,Stored row) {
        var quote=CanonicalQuoteDecoder.decode(row.document(),row.quoteDigest());
        if(!quote.quoteId().equals(row.quoteId()) ||
                !quote.scope().equals(new CanonicalSaleQuote.Scope(merchant,store,row.terminal(),row.originalActor())) ||
                !quote.policy().currency().code().equals(row.entry().currency()) ||
                quote.policy().currency().minorDigits()!=row.entry().minorDigits())throw unavailable();
        var action=FinancialReviewCommand.decode(row.action());
        if(!action.kind().equals(row.entry().kind().name()) ||
                !FinancialActionApproval.commandDigest(row.sale(),quote,action).equals(row.digest()))throw unavailable();
        List<Line> lines=switch(action) {
            case FinancialActionApproval.Cancel c -> List.of();
            case FinancialActionApproval.ItemRefund i -> i.selections().stream().map(selection->{
                if(selection.lineIndex()>=quote.lines().size())throw unavailable();
                var line=quote.lines().get(selection.lineIndex());
                if(selection.quantity()>line.quantity())throw unavailable();
                return new Line(selection.lineIndex(),line.barcode(),line.stockCode(),line.quantity(),selection.quantity());
            }).toList();
        };
        if(lines.size()!=row.entry().lineCount() ||
                lines.stream().mapToInt(Line::requestedQuantity).sum()!=row.entry().quantity() ||
                (lines.isEmpty()!="0".equals(row.entry().requestedAmountMinor())))throw unavailable();
        return new Detail(merchant,store,row.entry(),lines);
    }
    private static ResponseStatusException missing(){return new ResponseStatusException(HttpStatus.NOT_FOUND,"Financial request unavailable");}
    private static ResponseStatusException unavailable(){return new ResponseStatusException(HttpStatus.CONFLICT,"Financial request not pending or inconsistent");}
    private PosAuthorizationService.AuthorizedStore authorize(String identity,UUID merchant,UUID store) {
        var a=auth.requireStorePermission(identity,merchant,store,PosPermission.REFUND);
        if(a==null || a.userId()==null || a.role()!=MerchantRole.OWNER
                || merchant==null || store==null || !merchant.equals(a.merchantId()) || !store.equals(a.storeId()))
            throw denied();
        return a;
    }
    private static AccessDeniedException denied(){return new AccessDeniedException("Financial review denied");}
    public enum Kind {LOCAL_CANCEL,ITEM_REFUND}
    public record Entry(UUID requestId,Kind kind,Instant requestedAt,Instant expiresAt,String currency,
            int minorDigits,String requestedAmountMinor,int lineCount,int quantity) {}
    public record Page(UUID merchantId,UUID storeId,int page,boolean hasNext,List<Entry> entries) {
        public Page {entries=List.copyOf(entries);}
    }
}
