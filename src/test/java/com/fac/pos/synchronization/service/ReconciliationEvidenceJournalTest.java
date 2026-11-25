package com.fac.pos.synchronization.service;

import static org.junit.jupiter.api.Assertions.*;
import com.fac.pos.synchronization.port.ProviderReferenceAttestation.Kind;
import com.fac.pos.synchronization.port.ProviderReferenceAttestation.ReferenceScope;
import com.fac.pos.synchronization.port.ProviderStatusAttestation.Binding;
import com.fac.pos.synchronization.port.ProviderStatusAttestation.Observation;
import com.fac.pos.synchronization.port.ProviderStatusAttestation.VerifiedStatus;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

class ReconciliationEvidenceJournalTest {
    private final Instant now=Instant.parse("2026-11-25T09:00:00Z");
    private final ReferenceScope scope=new ReferenceScope(UUID.randomUUID(),UUID.randomUUID(),UUID.randomUUID(),UUID.randomUUID(),UUID.randomUUID());
    private final Binding acquiring=new Binding(scope,Kind.ACQUIRER,UUID.randomUUID(),"BANK_TEST","a".repeat(64));
    private final Binding tms=new Binding(scope,Kind.TMS,UUID.randomUUID(),"TMS_TEST","b".repeat(64));

    private VerifiedStatus proof(Binding b,Observation o,Instant at) {
        return new VerifiedStatus(b,o,"c".repeat(64),at);
    }

    @Test
    void validObservationsStayProviderSpecific() {
        for(var o:new Observation[]{Observation.CAPTURED,Observation.DECLINED,Observation.PENDING})
            assertDoesNotThrow(()->ReconciliationEvidenceJournal.validate(acquiring,proof(acquiring,o,now),now));
        for(var o:new Observation[]{Observation.RECORDED,Observation.REJECTED,Observation.PENDING})
            assertDoesNotThrow(()->ReconciliationEvidenceJournal.validate(tms,proof(tms,o,now),now));
        assertThrows(AccessDeniedException.class,()->ReconciliationEvidenceJournal.validate(acquiring,proof(acquiring,Observation.RECORDED,now),now));
        assertThrows(AccessDeniedException.class,()->ReconciliationEvidenceJournal.validate(tms,proof(tms,Observation.CAPTURED,now),now));
    }

    @Test
    void exactBindingIncludingScopeIssuerAndReferenceIsRequired() {
        var foreign=new ReferenceScope(scope.merchantId(),scope.storeId(),UUID.randomUUID(),scope.clientTransactionId(),scope.saleReservationId());
        for(var other:new Binding[]{
            tms,
            new Binding(foreign,Kind.ACQUIRER,acquiring.bindingId(),acquiring.issuer(),acquiring.referenceHmacSha256()),
            new Binding(scope,Kind.ACQUIRER,UUID.randomUUID(),acquiring.issuer(),acquiring.referenceHmacSha256()),
            new Binding(scope,Kind.ACQUIRER,acquiring.bindingId(),"OTHER",acquiring.referenceHmacSha256()),
            new Binding(scope,Kind.ACQUIRER,acquiring.bindingId(),acquiring.issuer(),"d".repeat(64))
        }) assertThrows(AccessDeniedException.class,()->ReconciliationEvidenceJournal.validate(acquiring,proof(other,Observation.CAPTURED,now),now));
    }

    @Test
    void observationTimeMustBeWithinFiveMinutesAndNotFuture() {
        assertDoesNotThrow(()->ReconciliationEvidenceJournal.validate(tms,proof(tms,Observation.RECORDED,now.minusSeconds(300)),now));
        for(var at:new Instant[]{now.minusSeconds(301),now.plusNanos(1)})
            assertThrows(AccessDeniedException.class,()->ReconciliationEvidenceJournal.validate(tms,proof(tms,Observation.RECORDED,at),now));
    }

    @Test
    void absentAndMalformedProofFailClosed() {
        assertThrows(AccessDeniedException.class,()->ReconciliationEvidenceJournal.validate(tms,null,now));
        assertThrows(AccessDeniedException.class,()->ReconciliationEvidenceJournal.validate(tms,
            new VerifiedStatus(tms,Observation.RECORDED,"not-a-digest",now),now));
        assertThrows(AccessDeniedException.class,()->ReconciliationEvidenceJournal.validate(tms,
            new VerifiedStatus(tms,null,"a".repeat(64),now),now));
    }
}
