package com.fac.pos.sales.service;

import com.fac.pos.pricing.model.CanonicalQuoteDecoder;
import com.fac.pos.pricing.model.CanonicalSaleQuote;
import com.fac.pos.reporting.model.DaySalesSummary;
import com.fac.pos.reporting.model.DayRefundSummary;
import com.fac.pos.sales.model.SaleLifecycle;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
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
    record Report(DaySalesSummary.Summary summary,long unboundReservationCount,
            DayRefundSummary.Summary refunds) {
        // Existing service fixtures and V1 response remain gross-only.
        Report(DaySalesSummary.Summary summary,long unboundReservationCount) {
            this(summary,unboundReservationCount,null);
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
                var refund=row.hasRefunds()?refunds.read(quote,row.sale()):null;
                if(refund!=null && refund.version()==0)throw new IllegalStateException("Missing refund history");
                sales.add(new DayRefundSummary.Entry(sale,refund==null?null:refund.ledger(),
                    refund!=null && refund.reviewRequired()));
            }
            var projection=DayRefundSummary.calculate(scope,window,asOf,sales);
            return new Report(projection.original(),unbound,projection);
        }));
    }
}
