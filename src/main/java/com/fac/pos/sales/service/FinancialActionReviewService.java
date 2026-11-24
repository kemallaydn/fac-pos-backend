package com.fac.pos.sales.service;

import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import java.time.Instant;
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
    public FinancialActionReviewService(PosAuthorizationService auth,NamedParameterJdbcTemplate sql,
            @Value("${fac.pos.sales.financial-review-enabled:false}") boolean enabled) {
        this.auth=auth;this.sql=sql;this.enabled=enabled;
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
            ORDER BY r.requested_at DESC,r.id DESC OFFSET :offset LIMIT :limit
            """,p,(rs,n)->new Entry(rs.getObject("id",UUID.class),Kind.valueOf(rs.getString("action_kind")),
                rs.getTimestamp("requested_at").toInstant(),rs.getTimestamp("expires_at").toInstant(),
                rs.getString("currency"),rs.getInt("minor_digits"),Long.toString(rs.getLong("amount_minor")),
                rs.getInt("line_count"),rs.getInt("quantity")));
        if(!actor.equals(authorize(identity,merchant,store)))throw denied();
        return new Page(merchant,store,page,page<1000 && rows.size()>limit,rows.stream().limit(limit).toList());
    }
    private PosAuthorizationService.AuthorizedStore authorize(String identity,UUID merchant,UUID store) {
        var a=auth.requireStorePermission(identity,merchant,store,PosPermission.REFUND);
        if(a==null || a.role()!=MerchantRole.OWNER || !merchant.equals(a.merchantId()) || !store.equals(a.storeId()))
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
