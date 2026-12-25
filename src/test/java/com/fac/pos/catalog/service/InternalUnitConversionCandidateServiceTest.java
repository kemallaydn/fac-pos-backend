package com.fac.pos.catalog.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.catalog.entity.InternalUnitDefinitionProposal;
import com.fac.pos.catalog.entity.InternalUnitDefinitionProposal.Dimension;
import com.fac.pos.catalog.entity.InternalUnitConversionCandidate;
import com.fac.pos.catalog.repository.InternalUnitDefinitionProposalRepository;
import com.fac.pos.catalog.repository.InternalUnitConversionCandidateRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.SliceImpl;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.List;
import org.springframework.security.access.AccessDeniedException;

class InternalUnitConversionCandidateServiceTest {
    private final PosAuthorizationService auth = mock(PosAuthorizationService.class);
    private final InternalUnitDefinitionProposalRepository units = mock(InternalUnitDefinitionProposalRepository.class);
    private final InternalUnitConversionCandidateRepository repo = mock(InternalUnitConversionCandidateRepository.class);
    private final PosAuditService audit = mock(PosAuditService.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final InternalUnitConversionCandidateService service =
        new InternalUnitConversionCandidateService(auth, units, repo, audit, jdbc);
    private final UUID merchant = UUID.randomUUID(), store = UUID.randomUUID();
    private final UUID a = UUID.randomUUID(), b = UUID.randomUUID();

    private void authorized() {
        when(jdbc.queryForList(anyString(), eq(UUID.class), eq(merchant)))
            .thenReturn(List.of(merchant));
        UUID actor = UUID.randomUUID();
        when(jdbc.queryForList(anyString(), eq(String.class), eq(merchant), eq(actor), eq(store), eq("owner")))
            .thenReturn(List.of("OWNER"));
        when(auth.requireStorePermission("owner", merchant, store, PosPermission.MANAGE_CATALOG))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(actor, merchant, store, MerchantRole.OWNER));
        when(units.findByIdAndMerchantIdAndStatus(eq(a), eq(merchant), any()))
            .thenReturn(Optional.of(unit(a, Dimension.MASS)));
        when(units.findByIdAndMerchantIdAndStatus(eq(b), eq(merchant), any()))
            .thenReturn(Optional.of(unit(b, Dimension.MASS)));
        when(repo.saveAndFlush(any(InternalUnitConversionCandidate.class)))
            .thenAnswer(call -> call.getArgument(0));
    }

    private InternalUnitDefinitionProposal unit(UUID id, Dimension dimension) {
        return new InternalUnitDefinitionProposal(id, merchant, store, "UNIT", dimension,
            3, UUID.randomUUID(), Instant.now());
    }

    @Test void deniedRoleMustNotTouchUnitOrCandidateData() {
        when(auth.requireStorePermission("cashier", merchant, store, PosPermission.MANAGE_CATALOG))
            .thenThrow(new AccessDeniedException("Denied"));
        assertThrows(AccessDeniedException.class,
            () -> service.propose("cashier", merchant, store, a, b, 1000, 1));
        assertThrows(AccessDeniedException.class,
            () -> service.read("cashier", merchant, store, UUID.randomUUID()));
        assertThrows(AccessDeniedException.class,
            () -> service.list("cashier", merchant, store, 0, 10));
        verifyNoInteractions(units, repo, audit, jdbc);
    }

    @Test void canonicalInverseAndDuplicatePairFailClosed() {
        authorized();
        var receipt = service.propose("owner", merchant, store, b, a, 1, 1000);
        boolean forward = Long.compareUnsigned(b.getMostSignificantBits(), a.getMostSignificantBits()) < 0
            || (b.getMostSignificantBits() == a.getMostSignificantBits()
                && Long.compareUnsigned(b.getLeastSignificantBits(), a.getLeastSignificantBits()) < 0);
        assertEquals(forward ? 1 : 1000, receipt.numerator());
        assertEquals(forward ? 1000 : 1, receipt.denominator());
        assertEquals(InternalUnitConversionCandidate.Status.PROPOSED_UNVERIFIED, receipt.status());
        verify(audit).record(eq(merchant), eq(store), isNull(), any(),
            eq("INTERNAL_UNIT_CONVERSION_PROPOSED"), eq(receipt.id()), isNull());
        when(repo.existsByMerchantIdAndLowerUnitIdAndUpperUnitId(eq(merchant), any(), any()))
            .thenReturn(true);
        assertThrows(IllegalArgumentException.class,
            () -> service.propose("owner", merchant, store, a, b, 1000, 1));
    }

    @Test void proposedDimensionMismatchMustNotWrite() {
        authorized();
        when(units.findByIdAndMerchantIdAndStatus(eq(b), eq(merchant), any()))
            .thenReturn(Optional.of(unit(b, Dimension.VOLUME)));
        assertThrows(IllegalArgumentException.class,
            () -> service.propose("owner", merchant, store, a, b, 1000, 1));
        verify(repo, never()).saveAndFlush(any());
        verifyNoInteractions(audit);
    }

    @Test void unsignedUuidOrderingAgreesWithPostgres() {
        UUID high = UUID.fromString("80000000-0000-0000-0000-000000000000");
        UUID low = UUID.fromString("7fffffff-ffff-ffff-ffff-ffffffffffff");
        assertTrue(high.compareTo(low) < 0);
        assertTrue(InternalUnitConversionCandidateService.comparePostgresUuid(high, low) > 0);
    }

    @Test void invalidRatioOrSameUnitNeverReadsOrWrites() {
        assertThrows(IllegalArgumentException.class,
            () -> service.propose("owner", merchant, store, a, a, 1, 1));
        assertThrows(IllegalArgumentException.class,
            () -> service.propose("owner", merchant, store, a, b, 2, 4));
        assertThrows(IllegalArgumentException.class,
            () -> service.propose("owner", merchant, store, a, b, 0, 1));
        verifyNoInteractions(auth, units, repo, audit, jdbc);
    }

    @Test
    void boundedContinuationPreservesExactCandidateAtFinalPermittedPage() {
        authorized();
        UUID id = UUID.randomUUID();
        UUID originStore = UUID.randomUUID();
        UUID lower = UUID.fromString("00000000-0000-4000-8000-000000000001");
        UUID upper = UUID.fromString("00000000-0000-4000-8000-000000000002");
        var entry = new InternalUnitConversionCandidate(id, merchant, originStore,
            lower, upper, new UnverifiedUnitRatio(1000, 1), UUID.randomUUID(), Instant.now());
        var state = InternalUnitConversionCandidate.Status.PROPOSED_UNVERIFIED;
        var sort = Sort.by(Sort.Direction.DESC, "createdAt", "id");
        for (int page : new int[]{999, 1000}) {
            var pageable = PageRequest.of(page, 1, sort);
            for (boolean next : new boolean[]{true, false}) {
                when(repo.findByMerchantIdAndStatus(merchant, state, pageable))
                    .thenReturn(new SliceImpl<>(List.of(entry), pageable, next));
                var result = service.list("owner", merchant, store, page, 1);
                assertEquals(merchant, result.merchantId());
                assertEquals(store, result.storeId());
                assertEquals(page, result.page());
                assertEquals(1, result.limit());
                assertEquals(page < 1000 && next, result.hasNext());
                assertEquals(List.of(new InternalUnitConversionCandidateService.Receipt(
                    id, merchant, originStore, lower, upper, 1000, 1, state)), result.candidates());
            }
        }
        verify(auth, times(4)).requireStorePermission(
            "owner", merchant, store, PosPermission.MANAGE_CATALOG);
        verify(repo, never()).saveAndFlush(any());
        verifyNoInteractions(units, audit, jdbc);
        clearInvocations(auth, repo);
        assertThrows(IllegalArgumentException.class,
            () -> service.list("owner", merchant, store, 1001, 1));
        verifyNoInteractions(auth, units, repo, audit, jdbc);
    }

    private InternalUnitConversionCandidate conversion(UUID id, UUID owner) {
        UUID lower = UUID.fromString("00000000-0000-4000-8000-000000000001");
        UUID upper = UUID.fromString("00000000-0000-4000-8000-000000000002");
        return new InternalUnitConversionCandidate(id, owner, store, lower, upper,
            new UnverifiedUnitRatio(1000, 1), UUID.randomUUID(), Instant.now());
    }

    @Test void wrongUnitOrWrongMerchantLockCannotWriteCandidate() {
        authorized();
        when(units.findByIdAndMerchantIdAndStatus(eq(a), eq(merchant), any()))
            .thenReturn(Optional.of(unit(UUID.randomUUID(), Dimension.MASS)));
        assertThrows(IllegalStateException.class,
            () -> service.propose("owner", merchant, store, a, b, 1000, 1));
        verifyNoInteractions(jdbc, repo, audit);
        authorized();
        when(jdbc.queryForList(anyString(), eq(UUID.class), eq(merchant)))
            .thenReturn(List.of(UUID.randomUUID()));
        assertThrows(java.util.NoSuchElementException.class,
            () -> service.propose("owner", merchant, store, a, b, 1000, 1));
        verify(repo, never()).saveAndFlush(any());
        verifyNoInteractions(audit);
    }

    @Test void malformedGraphScopeOrIdentityCannotWriteEvenWhenDisconnected() {
        authorized();
        var foreign = conversion(UUID.randomUUID(), UUID.randomUUID());
        when(repo.findTop2001ByMerchantIdAndStatusOrderByIdAsc(eq(merchant), any()))
            .thenReturn(List.of(foreign));
        assertThrows(IllegalStateException.class,
            () -> service.propose("owner", merchant, store, a, b, 1000, 1));
        var valid = conversion(UUID.randomUUID(), merchant);
        when(repo.findTop2001ByMerchantIdAndStatusOrderByIdAsc(eq(merchant), any()))
            .thenReturn(List.of(valid, valid));
        assertThrows(IllegalStateException.class,
            () -> service.propose("owner", merchant, store, a, b, 1000, 1));
        verify(repo, never()).saveAndFlush(any());
        verifyNoInteractions(audit);
    }

    @Test void exactReadAndListRejectWrongTenantRepeatedPairsAndBadRatios() {
        authorized();
        UUID id = UUID.randomUUID();
        var good = conversion(id, merchant);
        var foreign = conversion(id, UUID.randomUUID());
        var wrong = conversion(UUID.randomUUID(), merchant);
        var broken = spy(conversion(id, merchant));
        doReturn(0L).when(broken).getDenominator();
        var status = InternalUnitConversionCandidate.Status.PROPOSED_UNVERIFIED;
        for (var invalid : List.of(foreign, wrong, broken)) {
            when(repo.findByIdAndMerchantIdAndStatus(id, merchant, status))
                .thenReturn(Optional.of(invalid));
            assertThrows(IllegalStateException.class, () ->
                service.read("owner", merchant, store, id));
        }
        for (var invalid : List.of(
                new SliceImpl<>(List.of(good, wrong), PageRequest.of(0, 2), false),
                new SliceImpl<>(List.of(good), PageRequest.of(0, 2), true),
                new SliceImpl<>(List.of(foreign), PageRequest.of(0, 2), false),
                new SliceImpl<>(List.of(broken), PageRequest.of(0, 2), false))) {
            when(repo.findByMerchantIdAndStatus(eq(merchant), eq(status), any()))
                .thenReturn(invalid);
            assertThrows(IllegalStateException.class, () ->
                service.list("owner", merchant, store, 0, 2));
        }
        when(repo.findByIdAndMerchantIdAndStatus(id, merchant, status))
            .thenReturn(Optional.of(good));
        assertEquals(id, service.read("owner", merchant, store, id).id());
        verify(repo, never()).saveAndFlush(any());
        verifyNoInteractions(audit);
    }


    @Test
    void afterLockDemotedActorCannotReadGraphOrWriteCandidate() {
        authorized();
        when(jdbc.queryForList(anyString(), eq(String.class), eq(merchant), any(UUID.class), eq(store), eq("owner")))
            .thenReturn(List.of("AUDITOR"));
        assertThrows(AccessDeniedException.class, () ->
            service.propose("owner", merchant, store, a, b, 2, 1));
        verifyNoInteractions(repo, audit);
    }

    @Test
    void savedCandidateMustRetainExactProposedRatioAndActor() {
        authorized();
        when(repo.saveAndFlush(any(InternalUnitConversionCandidate.class))).thenAnswer(call -> {
            InternalUnitConversionCandidate candidate = call.getArgument(0);
            return new InternalUnitConversionCandidate(candidate.getId(), merchant, store,
                candidate.getLowerUnitId(), candidate.getUpperUnitId(),
                new UnverifiedUnitRatio(13, 1), candidate.getProposedBy(), Instant.now());
        });
        assertThrows(IllegalStateException.class, () ->
            service.propose("owner", merchant, store, a, b, 2, 1));
        verifyNoInteractions(audit);
    }
}
