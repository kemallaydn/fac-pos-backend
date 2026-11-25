package com.fac.pos.synchronization.service;

import com.fac.pos.synchronization.port.ProviderReferenceAttestation.Kind;
import com.fac.pos.synchronization.port.ProviderReferenceAttestation.ReferenceScope;
import com.fac.pos.synchronization.port.ProviderStatusAttestation;
import com.fac.pos.synchronization.port.ProviderStatusAttestation.Binding;
import com.fac.pos.synchronization.port.ProviderStatusAttestation.VerifiedStatus;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** Dormant internal journal. An observation is never a release or resolution. */
final class ReconciliationEvidenceJournal {
    record Recorded(UUID id, boolean duplicate) {}
    private final ReconciliationReviewAdmission admission;
    private final ProviderStatusAttestation verifier;
    private final NamedParameterJdbcTemplate sql;
    private final TransactionTemplate tx;
    private final Clock clock;

    ReconciliationEvidenceJournal(ReconciliationReviewAdmission admission, ProviderStatusAttestation verifier,
            NamedParameterJdbcTemplate sql, PlatformTransactionManager manager, Clock clock) {
        this.admission=Objects.requireNonNull(admission);
        this.verifier=Objects.requireNonNull(verifier);
        this.sql=Objects.requireNonNull(sql);
        this.clock=Objects.requireNonNull(clock);
        tx=new TransactionTemplate(Objects.requireNonNull(manager));
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    Recorded record(String requester,String reviewer,ReconciliationReviewAdmission.Scope scope,
            UUID id,Kind kind,String opaqueEvidence) {
        if(id==null || kind==null || opaqueEvidence==null || opaqueEvidence.isBlank()
                || opaqueEvidence.length()>16384)throw denied();
        var context=admission.inspect(requester,reviewer,scope);
        var binding=loadBinding(context,kind);
        // Independent local verification outside the transaction; no raw proof stored.
        VerifiedStatus proof;
        try {
            proof=verifier.verify(binding,opaqueEvidence).orElseThrow(ReconciliationEvidenceJournal::denied);
        } catch(RuntimeException failure) {
            throw denied();
        }
        validate(binding,proof,clock.instant());
        return Objects.requireNonNull(tx.execute(status->{
            var p=params(context,kind).addValue("id",id);
            var locked=sql.query("""
                SELECT id FROM pos_sale_idempotency_keys
                WHERE id=:sale AND merchant_id=:merchant AND store_id=:store AND terminal_id=:terminal
                  AND client_transaction_id=:transaction AND state='RESERVED' FOR UPDATE
                """,p,(rs,n)->rs.getObject("id",UUID.class));
            if(locked.size()!=1 || !context.saleReservationId().equals(locked.getFirst()))throw denied();
            if(!context.equals(admission.inspect(requester,reviewer,scope))
                    || !binding.equals(loadBinding(context,kind)))throw denied();
            Instant now=clock.instant().truncatedTo(ChronoUnit.MICROS);
            validate(binding,proof,now);
            p.addValue("binding",binding.bindingId()).addValue("digest",proof.evidenceSha256())
                .addValue("observation",proof.observation().name())
                .addValue("observed",Timestamp.from(proof.observedAt().truncatedTo(ChronoUnit.MICROS)))
                .addValue("recorded",Timestamp.from(now));
            int inserted=sql.update("""
                INSERT INTO pos_reconciliation_review_evidence
                    (id,merchant_id,store_id,terminal_id,sale_key_id,case_id,requester_id,reviewer_id,
                     provider_kind,binding_id,evidence_sha256,observation,observed_at,recorded_at)
                VALUES (:id,:merchant,:store,:terminal,:sale,:caseId,:requester,:reviewer,
                    :kind,:binding,:digest,:observation,:observed,:recorded)
                ON CONFLICT (id) DO NOTHING
                """,p);
            if(inserted==0) {
                Integer exact=sql.queryForObject("""
                    SELECT count(*) FROM pos_reconciliation_review_evidence
                    WHERE id=:id AND merchant_id=:merchant AND store_id=:store AND terminal_id=:terminal
                      AND sale_key_id=:sale AND case_id=:caseId AND requester_id=:requester AND reviewer_id=:reviewer
                      AND provider_kind=:kind AND binding_id=:binding AND evidence_sha256=:digest
                      AND observation=:observation AND observed_at=:observed AND disposition='HOLD'
                    """,p,Integer.class);
                if(exact==null || exact!=1)throw denied();
                return new Recorded(id,true);
            }
            if(inserted!=1)throw denied();
            if(sql.update("""
                INSERT INTO pos_audit_events(id,merchant_id,store_id,terminal_id,actor_user_id,
                    action,subject_id,approval_reference,created_at)
                VALUES (:audit,:merchant,:store,:terminal,:reviewer,
                    'RECONCILIATION_EVIDENCE_RECORDED',:caseId,:reference,:recorded)
                """,p.addValue("audit",UUID.randomUUID()).addValue("reference",id.toString()))!=1)throw denied();
            return new Recorded(id,false);
        }));
    }

    private Binding loadBinding(ReconciliationReviewAdmission.ReviewContext context,Kind kind) {
        var scope=context.scope();
        var expected=new ReferenceScope(scope.merchantId(),scope.storeId(),scope.terminalId(),
            scope.clientTransactionId(),context.saleReservationId());
        var rows=sql.query("""
            SELECT id,provider_issuer,reference_hmac_sha256
            FROM pos_sale_provider_reference_bindings
            WHERE merchant_id=:merchant AND store_id=:store AND terminal_id=:terminal
              AND sale_key_id=:sale AND provider_kind=:kind
            """,params(context,kind),(rs,n)->new Binding(expected,kind,rs.getObject("id",UUID.class),
                rs.getString("provider_issuer"),rs.getString("reference_hmac_sha256")));
        if(rows.size()!=1)throw denied();
        return rows.getFirst();
    }

    static void validate(Binding expected,VerifiedStatus proof,Instant now) {
        if(expected==null || proof==null || !expected.equals(proof.binding()) || expected.bindingId()==null
                || expected.kind()==null || expected.scope()==null
                || expected.issuer()==null || !expected.issuer().matches("[A-Za-z0-9._:-]{1,100}")
                || !digest(expected.referenceHmacSha256()) || !digest(proof.evidenceSha256())
                || proof.observation()==null || proof.observedAt()==null || now==null
                || proof.observedAt().isAfter(now) || proof.observedAt().isBefore(now.minusSeconds(300)))throw denied();
        boolean valid=switch(expected.kind()) {
            case ACQUIRER -> switch(proof.observation()) {
                case CAPTURED,DECLINED,PENDING -> true;
                default -> false;
            };
            case TMS -> switch(proof.observation()) {
                case RECORDED,REJECTED,PENDING -> true;
                default -> false;
            };
        };
        if(!valid)throw denied();
    }

    private static boolean digest(String value){return value!=null && value.matches("[0-9a-f]{64}");}
    private static MapSqlParameterSource params(ReconciliationReviewAdmission.ReviewContext context,Kind kind) {
        var s=context.scope();
        return new MapSqlParameterSource().addValue("merchant",s.merchantId()).addValue("store",s.storeId())
            .addValue("terminal",s.terminalId()).addValue("transaction",s.clientTransactionId())
            .addValue("sale",context.saleReservationId()).addValue("caseId",s.caseId())
            .addValue("requester",context.requesterUserId()).addValue("reviewer",context.reviewerUserId())
            .addValue("kind",kind.name());
    }
    private static AccessDeniedException denied(){return new AccessDeniedException("Reconciliation evidence unavailable");}
}
