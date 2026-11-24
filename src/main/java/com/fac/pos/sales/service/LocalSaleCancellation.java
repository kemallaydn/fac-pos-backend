package com.fac.pos.sales.service;

import com.fac.pos.pricing.model.CanonicalSaleQuote;
import com.fac.pos.sales.model.SaleCancellationPolicy;
import com.fac.pos.sales.model.SaleLifecycle;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.Objects;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** Dormant internal zero-money cancellation, no provider/fiscal action or authorization. */
final class LocalSaleCancellation {
    record Cancelled(UUID cancellationId,int tenderVersion,boolean duplicate) {}
    private record Stored(UUID cancellationId,UUID actor,int version) {}
    private final NamedParameterJdbcTemplate sql;
    private final SplitTenderJournal journal;
    private final TransactionTemplate tx;
    private final Clock clock;

    LocalSaleCancellation(NamedParameterJdbcTemplate sql,PlatformTransactionManager manager,Clock clock) {
        this.sql=Objects.requireNonNull(sql);this.clock=Objects.requireNonNull(clock);
        journal=new SplitTenderJournal(sql,manager,clock);
        tx=new TransactionTemplate(Objects.requireNonNull(manager));
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }
    Cancelled cancel(CanonicalSaleQuote quote,UUID sale,UUID cancellationId,UUID actor,int expectedVersion) {
        Objects.requireNonNull(quote);Objects.requireNonNull(sale);
        Objects.requireNonNull(cancellationId);Objects.requireNonNull(actor);
        if(expectedVersion<0 || expectedVersion>60)throw conflict();
        return Objects.requireNonNull(tx.execute(status->{
            // Shared reservation lock and exact durable quote/funding reconstruction.
            var snapshot=journal.read(quote,sale);
            var scope=quote.scope();
            var p=new MapSqlParameterSource().addValue("merchant",scope.merchantId())
                .addValue("store",scope.storeId()).addValue("terminal",scope.terminalId())
                .addValue("originalActor",scope.actorId()).addValue("quote",quote.quoteId())
                .addValue("sale",sale).addValue("id",cancellationId).addValue("actor",actor)
                .addValue("version",expectedVersion);
            var stored=sql.query("""
                SELECT cancellation_id,actor_user_id,tender_version FROM pos_local_sale_cancellations
                WHERE merchant_id=:merchant AND sale_key_id=:sale AND quote_id=:quote
                  AND store_id=:store AND terminal_id=:terminal AND original_actor_id=:originalActor
                """,p,(rs,n)->new Stored(rs.getObject("cancellation_id",UUID.class),
                    rs.getObject("actor_user_id",UUID.class),rs.getInt("tender_version")));
            if(snapshot.version()!=expectedVersion)throw conflict();
            if(!stored.isEmpty()) {
                if(stored.size()!=1 || !stored.getFirst().equals(new Stored(cancellationId,actor,expectedVersion)))
                    throw conflict();
                return new Cancelled(cancellationId,expectedVersion,true);
            }
            // Includes historical cases: do not reinterpret an earlier uncertainty as a local cancellation.
            Integer blocked=sql.queryForObject("""
                SELECT count(*) FROM (
                    SELECT sale_key_id FROM pos_sale_funding_seals WHERE sale_key_id=:sale
                    UNION ALL SELECT sale_key_id FROM pos_sale_lifecycle_events WHERE sale_key_id=:sale
                    UNION ALL SELECT sale_key_id FROM pos_sale_reconciliation_cases WHERE sale_key_id=:sale
                    UNION ALL SELECT sale_key_id FROM pos_refund_events WHERE sale_key_id=:sale
                ) x
                """,p,Integer.class);
            if(blocked==null || blocked!=0 ||
                    SaleCancellationPolicy.assess(snapshot.funding(),SaleLifecycle.initial(),false,false,false)
                        !=SaleCancellationPolicy.Decision.LOCAL_CANCEL)throw conflict();
            if(sql.update("""
                INSERT INTO pos_local_sale_cancellations
                    (sale_key_id,merchant_id,store_id,terminal_id,original_actor_id,quote_id,
                     actor_user_id,cancellation_id,tender_version,cancelled_at)
                VALUES (:sale,:merchant,:store,:terminal,:originalActor,:quote,:actor,:id,:version,:at)
                """,p.addValue("at",Timestamp.from(clock.instant())))!=1)throw conflict();
            return new Cancelled(cancellationId,expectedVersion,false);
        }));
    }
    private static IllegalStateException conflict(){return new IllegalStateException("Local sale cancellation conflict");}
}
