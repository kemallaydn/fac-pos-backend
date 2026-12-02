package com.fac.pos.pricing.service;

import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.catalog.repository.InternalCatalogProductRepository;
import com.fac.pos.pricing.entity.InternalPriceDraft;
import com.fac.pos.pricing.entity.InternalPriceDraft.State;
import com.fac.pos.pricing.repository.InternalPriceDraftRepository;
import java.time.Clock;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Default-OFF trusted admin draft storage ONLY. No public price read port,
 * published price, currency/tax authority, stock, quote or payment connection.
 */
@Service
@ConditionalOnProperty(prefix = "fac.pos.pricing", name = "internal-draft-enabled",
    havingValue = "true")
public class InternalPriceDraftService {
    private final PosAuthorizationService authorization;
    private final InternalCatalogProductRepository products;
    private final InternalPriceDraftRepository drafts;
    private final PosAuditService audit;
    private final Clock clock;

    public InternalPriceDraftService(PosAuthorizationService authorization,
            InternalCatalogProductRepository products,
            InternalPriceDraftRepository drafts, PosAuditService audit) {
        this.authorization = authorization;
        this.products = products;
        this.drafts = drafts;
        this.audit = audit;
        this.clock = Clock.systemUTC();
    }

    /**
     * Exact explicitly declared minor units are an UNAPPROVED draft amount,
     * never a current sale/quote price. No implicit currency or unit fallback.
     */
    @Transactional
    public DraftReceipt createDraft(String verifiedActor, UUID merchantId, UUID storeId,
            UUID productId, String currencyCode, int minorDigits, long unitPriceMinor) {
        checkIdentity(productId);
        checkAmount(currencyCode, minorDigits, unitPriceMinor);
        var scope = authorization.requireStorePermission(
            verifiedActor, merchantId, storeId, PosPermission.MANAGE_CATALOG);
        requireActiveProduct(merchantId, productId);
        var draft = new InternalPriceDraft(UUID.randomUUID(), merchantId, storeId,
            productId, currencyCode, minorDigits, unitPriceMinor, clock.instant());
        var saved = drafts.saveAndFlush(draft);
        audit.record(merchantId, storeId, null, scope.userId(),
            "INTERNAL_PRICE_DRAFT_CREATED", saved.getId(), null);
        return receipt(saved);
    }

    @Transactional(readOnly = true)
    public DraftReceipt readDraft(String verifiedActor, UUID merchantId,
            UUID storeId, UUID draftId) {
        checkIdentity(draftId);
        authorization.requireStorePermission(
            verifiedActor, merchantId, storeId, PosPermission.MANAGE_CATALOG);
        return receipt(requireActiveDraft(merchantId, storeId, draftId));
    }

    /**
     * Authenticated product+currency retrieval avoids UUID-only client state
     * and still cannot confer a published price or provider authority.
     */
    @Transactional(readOnly = true)
    public DraftReceipt readDraftForProduct(String verifiedActor, UUID merchantId,
            UUID storeId, UUID productId, String currencyCode) {
        checkIdentity(productId);
        if (currencyCode == null || !currencyCode.matches("[A-Z]{3}")) {
            throw new IllegalArgumentException("Invalid draft currency code");
        }
        authorization.requireStorePermission(
            verifiedActor, merchantId, storeId, PosPermission.MANAGE_CATALOG);
        requireActiveProduct(merchantId, productId);
        var draft = drafts.findByMerchantIdAndStoreIdAndProductIdAndCurrencyCodeAndState(
                merchantId, storeId, productId, currencyCode, State.DRAFT)
            .orElseThrow(() -> new NoSuchElementException("Price draft unavailable"));
        return receipt(draft);
    }

    /**
     * Old versions cannot rewrite a newer draft. Product/store/currency/scale
     * cannot be reassigned. Audit and JPA write share one transaction.
     */
    @Transactional
    public DraftReceipt reviseDraft(String verifiedActor, UUID merchantId, UUID storeId,
            UUID draftId, long expectedVersion, long nextUnitPriceMinor) {
        checkIdentity(draftId);
        if (expectedVersion < 0 || nextUnitPriceMinor <= 0) {
            throw new IllegalArgumentException("Invalid draft version or amount");
        }
        var scope = authorization.requireStorePermission(
            verifiedActor, merchantId, storeId, PosPermission.MANAGE_CATALOG);
        var draft = requireActiveDraft(merchantId, storeId, draftId);
        if (draft.getRowVersion() == null ||
                draft.getRowVersion().longValue() != expectedVersion) {
            throw new OptimisticLockingFailureException("Stale internal price draft");
        }
        draft.revise(nextUnitPriceMinor, clock.instant());
        var saved = drafts.saveAndFlush(draft);
        audit.record(merchantId, storeId, null, scope.userId(),
            "INTERNAL_PRICE_DRAFT_REVISED", saved.getId(), null);
        return receipt(saved);
    }

    private InternalPriceDraft requireActiveDraft(UUID merchantId, UUID storeId, UUID draftId) {
        var draft = drafts.findByIdAndMerchantIdAndStoreIdAndState(
                draftId, merchantId, storeId, State.DRAFT)
            .orElseThrow(() -> new NoSuchElementException("Price draft unavailable"));
        requireActiveProduct(merchantId, draft.getProductId());
        return draft;
    }

    private void requireActiveProduct(UUID merchantId, UUID productId) {
        products.findByIdAndMerchantIdAndActiveTrue(productId, merchantId)
            .orElseThrow(() -> new NoSuchElementException("Active product unavailable"));
    }

    private static void checkIdentity(UUID id) {
        if (id == null) throw new IllegalArgumentException("Invalid product/draft identity");
    }

    private static void checkAmount(String currency, int digits, long amount) {
        if (currency == null || !currency.matches("[A-Z]{3}")
                || digits < 0 || digits > 3 || amount <= 0) {
            throw new IllegalArgumentException("Invalid unapproved draft money metadata");
        }
    }

    private static DraftReceipt receipt(InternalPriceDraft draft) {
        if (draft.getRowVersion() == null || draft.getState() != State.DRAFT) {
            throw new IllegalStateException("Unverified draft persistence state");
        }
        return new DraftReceipt(draft.getId(), draft.getMerchantId(),
            draft.getStoreId(), draft.getProductId(), draft.getCurrencyCode(),
            draft.getMinorDigits(), draft.getUnitPriceMinor(),
            draft.getRowVersion(), draft.getState());
    }

    /** Private service receipt: NEVER a sellable quote, price or financial approval. */
    public record DraftReceipt(UUID id, UUID merchantId, UUID storeId,
            UUID productId, String currencyCode, int minorDigits,
            long unitPriceMinor, long version, State state) {}
}
