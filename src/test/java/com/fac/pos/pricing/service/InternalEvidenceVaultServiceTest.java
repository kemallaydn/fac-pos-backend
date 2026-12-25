package com.fac.pos.pricing.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.catalog.entity.InternalCatalogProduct;
import com.fac.pos.catalog.repository.InternalCatalogProductRepository;
import com.fac.pos.pricing.entity.InternalPriceDraft;
import com.fac.pos.pricing.entity.InternalPricePolicyEvidenceSubmission;
import com.fac.pos.pricing.entity.InternalPricePolicyEvidenceSubmission.Category;
import com.fac.pos.pricing.entity.InternalPricePolicyEvidenceSubmission.Status;
import com.fac.pos.pricing.entity.InternalPricePolicyIntegrityFinding;
import com.fac.pos.pricing.entity.InternalPriceReviewProposal;
import com.fac.pos.pricing.model.BoundedEvidenceDigest;
import com.fac.pos.pricing.model.QuoteAmountCalculator.TaxRounding;
import com.fac.pos.pricing.model.QuoteAmountCalculator.TaxTreatment;
import com.fac.pos.pricing.repository.InternalEvidenceVaultRepository;
import com.fac.pos.pricing.repository.InternalPriceDraftRepository;
import com.fac.pos.pricing.repository.InternalPricePolicyEvidenceSubmissionRepository;
import com.fac.pos.pricing.repository.InternalPriceReviewProposalRepository;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

/** No issuer/legal approval, no public raw bytes. */
class InternalEvidenceVaultServiceTest {
    private final UUID merchant=UUID.randomUUID(), store=UUID.randomUUID(),
        product=UUID.randomUUID(), draftId=UUID.randomUUID(), proposalId=UUID.randomUUID(),
        claimId=UUID.randomUUID(), submitter=UUID.randomUUID(), owner=UUID.randomUUID();
    private final byte[] bytes = "untrusted content".getBytes(StandardCharsets.UTF_8);
    private final String digest = BoundedEvidenceDigest.sha256(bytes);
    private final PosAuthorizationService auth=mock(PosAuthorizationService.class);
    private final InternalPricePolicyEvidenceSubmissionRepository claims=
        mock(InternalPricePolicyEvidenceSubmissionRepository.class);
    private final InternalPriceReviewProposalRepository proposals=
        mock(InternalPriceReviewProposalRepository.class);
    private final InternalPriceDraftRepository drafts=mock(InternalPriceDraftRepository.class);
    private final InternalCatalogProductRepository products=mock(InternalCatalogProductRepository.class);
    private final InternalEvidenceVaultRepository vault=mock(InternalEvidenceVaultRepository.class);
    private final InternalPricePolicyIntegrityService integrity=mock(InternalPricePolicyIntegrityService.class);
    private final PosAuditService audit=mock(PosAuditService.class);
    private final InternalEvidenceVaultCipher cipher = new InternalEvidenceVaultCipher(
        java.util.Base64.getEncoder().encodeToString(
            "0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8)));
    private final InternalEvidenceVaultService service =
        new InternalEvidenceVaultService(auth, claims, proposals, drafts, products,
            vault, cipher, integrity, audit);
    private final InternalPriceDraft draft = new InternalPriceDraft(draftId, merchant,
        store, product, "TRY", 2, 9_007_199_254_740_993L, Instant.now());
    private final InternalPriceReviewProposal review = new InternalPriceReviewProposal(
        proposalId, merchant, store, draftId, 4, 9_007_199_254_740_993L, "TRY", 2,
        "EA", TaxTreatment.INCLUDED, TaxRounding.HALF_UP, 2_000,
        Instant.parse("2027-01-01T00:00:00Z"),
        Instant.parse("2027-02-01T00:00:00Z"), Instant.now());

    private InternalPricePolicyEvidenceSubmission claim() {
        return new InternalPricePolicyEvidenceSubmission(claimId, merchant, store,
            proposalId, 4, Category.TAX, digest, submitter, Instant.now());
    }

    @BeforeEach
    void fixture() {
        ReflectionTestUtils.setField(draft, "rowVersion", 4L);
        when(auth.requireStorePermission("submitter", merchant, store,
                PosPermission.MANAGE_CATALOG))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                submitter,merchant,store,MerchantRole.MANAGER));
        when(auth.requireStorePermission("owner", merchant, store, PosPermission.MANAGE_CATALOG))
            .thenReturn(new PosAuthorizationService.AuthorizedStore(
                owner,merchant,store,MerchantRole.OWNER));
        when(claims.findByIdAndMerchantIdAndStoreIdAndStatus(
                claimId,merchant,store,Status.SUBMITTED_UNVERIFIED))
            .thenReturn(Optional.of(claim()));
        when(proposals.findByIdAndMerchantIdAndStoreIdAndState(
                proposalId,merchant,store,InternalPriceReviewProposal.State.PROPOSED))
            .thenReturn(Optional.of(review));
        when(drafts.findByIdAndMerchantIdAndStoreIdAndState(
                draftId,merchant,store,InternalPriceDraft.State.DRAFT))
            .thenReturn(Optional.of(draft));
        when(products.findByIdAndMerchantIdAndActiveTrue(product,merchant))
            .thenReturn(Optional.of(new InternalCatalogProduct(
                product,merchant,"SKU-E","Evidence",Instant.now())));
        when(vault.insert(any(),any(),any(),anyLong(),anyString(),any(),
                any(),any())).thenReturn(1);
    }

    @Test
    void originalSubmitterSealsExactClaimAndAuditsWithoutReturningBytes() {
        var receipt=service.storeClaim("submitter",merchant,store,claimId,bytes);
        assertEquals("STORED_UNVERIFIED",receipt.status());
        assertEquals(claimId,receipt.claimId());
        verify(vault).insert(eq(merchant),eq(store),eq(claimId),eq(4L),eq(digest),
            eq(submitter),any(),any());
        verify(audit).record(eq(merchant),eq(store),isNull(),eq(submitter),
            eq("INTERNAL_PRICE_EVIDENCE_ENCRYPTED"),eq(claimId),isNull());
    }

    @Test
    void independentOwnerVerifiesDecryptedBytesAndServiceWipesTheBuffer() {
        var scope=new InternalEvidenceVaultCipher.Scope(merchant,store,claimId,4,digest);
        var sealed=cipher.seal(scope,bytes);
        when(vault.findScoped(merchant,store,claimId)).thenReturn(Optional.of(
            new InternalEvidenceVaultRepository.Envelope(4,digest,submitter,1,sealed)));
        AtomicReference<byte[]> decrypted=new AtomicReference<>();
        var expected=new InternalPricePolicyIntegrityService.IntegrityReceipt(
            UUID.randomUUID(),claimId,InternalPricePolicyIntegrityFinding.Outcome.MATCHED_UNVERIFIED,
            InternalPricePolicyIntegrityFinding.Status.INTEGRITY_ONLY,owner);
        when(integrity.checkClaim(eq("owner"),eq(merchant),eq(store),eq(claimId),
                any(byte[].class))).thenAnswer(call->{
                    byte[] raw=call.getArgument(4);
                    assertArrayEquals(bytes,raw);
                    decrypted.set(raw);
                    return expected;
                });
        assertEquals(expected,service.verifyStoredClaim("owner",merchant,store,claimId));
        assertNotNull(decrypted.get());
        assertTrue(Arrays.equals(new byte[bytes.length],decrypted.get()));
    }

    @Test
    void ownerCannotStoreOtherUsersClaimAndManagerCannotDecrypt() {
        assertThrows(AccessDeniedException.class,
            () -> service.storeClaim("owner",merchant,store,claimId,bytes));
        assertThrows(AccessDeniedException.class,
            () -> service.verifyStoredClaim("submitter",merchant,store,claimId));
        verifyNoInteractions(vault,integrity,audit);
    }

    @Test
    void badBytesAndStaleDraftAreNeverEncryptedOrAudited() {
        assertThrows(IllegalArgumentException.class,
            () -> service.storeClaim("submitter",merchant,store,claimId,
                "wrong contents".getBytes(StandardCharsets.UTF_8)));
        ReflectionTestUtils.setField(draft,"rowVersion",5L);
        assertThrows(OptimisticLockingFailureException.class,
            () -> service.storeClaim("submitter",merchant,store,claimId,bytes));
        verifyNoInteractions(vault,integrity,audit);
    }

    @Test
    void enabledWithoutServerKeyFailsConstruction() {
        assertThrows(IllegalStateException.class,()->new InternalEvidenceVaultService(
            auth,claims,proposals,drafts,products,vault,
            new InternalEvidenceVaultCipher(""),integrity,audit));
    }

    @Test
    void forgedPayloadRejectedBeforeAnyRepositoryRead() {
        assertThrows(IllegalArgumentException.class,
            () -> service.storeClaim("submitter",merchant,store,claimId,null));
        assertThrows(IllegalArgumentException.class,
            () -> service.storeClaim("submitter",merchant,store,claimId,new byte[0]));
        assertThrows(IllegalArgumentException.class,
            () -> service.verifyStoredClaim("owner",merchant,store,null));
        verifyNoInteractions(claims,proposals,drafts,products,vault,integrity,audit);
    }

    @Test
    void digestAndEncryptionUseSameOwnedSnapshotEvenWhenCallerMutatesArray() {
        byte[] expected = bytes.clone();
        var observingCipher = spy(cipher);
        var observedPlaintext = new AtomicReference<byte[]>();
        var stored = new AtomicReference<InternalEvidenceVaultCipher.Sealed>();
        doAnswer(invocation -> {
            observedPlaintext.set(invocation.getArgument(1));
            Arrays.fill(bytes, (byte) 'X'); // deterministic caller mutation between digest and seal
            return invocation.callRealMethod();
        }).when(observingCipher).seal(any(), any(byte[].class));
        when(vault.insert(any(), any(), any(), anyLong(), anyString(), any(), any(), any()))
            .thenAnswer(invocation -> { stored.set(invocation.getArgument(6)); return 1; });
        var isolated = new InternalEvidenceVaultService(auth, claims, proposals, drafts,
            products, vault, observingCipher, integrity, audit);
        isolated.storeClaim("submitter", merchant, store, claimId, bytes);
        var scope = new InternalEvidenceVaultCipher.Scope(merchant, store, claimId, 4, digest);
        byte[] decrypted = cipher.open(scope, stored.get());
        try {
            assertArrayEquals(expected, decrypted);
            assertEquals(digest, BoundedEvidenceDigest.sha256(decrypted));
            assertArrayEquals(new byte[expected.length], observedPlaintext.get());
            assertEquals((byte) 'X', bytes[0]);
        } finally {
            Arrays.fill(decrypted, (byte) 0);
            Arrays.fill(expected, (byte) 0);
        }
    }

    @Test
    void foreignClaimCannotReachEncryptionOrVault() {
        var foreign = new InternalPricePolicyEvidenceSubmission(claimId, UUID.randomUUID(), store,
            proposalId, 4, Category.TAX, digest, submitter, Instant.now());
        when(claims.findByIdAndMerchantIdAndStoreIdAndStatus(claimId, merchant, store,
            Status.SUBMITTED_UNVERIFIED)).thenReturn(Optional.of(foreign));
        assertThrows(java.util.NoSuchElementException.class,
            () -> service.storeClaim("submitter", merchant, store, claimId, bytes));
        assertThrows(java.util.NoSuchElementException.class,
            () -> service.verifyStoredClaim("owner", merchant, store, claimId));
        verifyNoInteractions(vault, integrity, audit);
    }
}
