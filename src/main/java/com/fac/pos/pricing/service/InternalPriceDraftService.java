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
import java.util.Objects;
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
        UUID draftId = UUID.randomUUID();
        var draft = new InternalPriceDraft(draftId, merchantId, storeId,
            productId, currencyCode, minorDigits, unitPriceMinor, clock.instant());
        var saved = drafts.saveAndFlush(draft);
        var result = exactReceipt(saved, merchantId, storeId, draftId, productId, currencyCode,
            minorDigits, unitPriceMinor, 0);
        audit.record(merchantId, storeId, null, scope.userId(),
            "INTERNAL_PRICE_DRAFT_CREATED", result.id(), null);
        return result;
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
        var result = scopedReceipt(draft, merchantId, storeId);
        if (!productId.equals(result.productId()) || !currencyCode.equals(result.currencyCode())) {
            throw invalidPersistence();
        }
        return result;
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
        if (expectedVersion == Long.MAX_VALUE) {
            throw new OptimisticLockingFailureException("Internal price draft version exhausted");
        }
        var before = receipt(draft);
        draft.revise(nextUnitPriceMinor, clock.instant());
        var saved = drafts.saveAndFlush(draft);
        var result = exactReceipt(saved, merchantId, storeId, draftId, before.productId(),
            before.currencyCode(), before.minorDigits(), nextUnitPriceMinor, expectedVersion + 1);
        audit.record(merchantId, storeId, null, scope.userId(),
            "INTERNAL_PRICE_DRAFT_REVISED", result.id(), null);
        return result;
    }

    private InternalPriceDraft requireActiveDraft(UUID merchantId, UUID storeId, UUID draftId) {
        var draft = drafts.findByIdAndMerchantIdAndStoreIdAndState(
                draftId, merchantId, storeId, State.DRAFT)
            .orElseThrow(() -> new NoSuchElementException("Price draft unavailable"));
        var stored = scopedReceipt(draft, merchantId, storeId);
        if (!draftId.equals(stored.id())) throw invalidPersistence();
        requireActiveProduct(merchantId, stored.productId());
        return draft;
    }

    private void requireActiveProduct(UUID merchantId, UUID productId) {
        var product = products.findByIdAndMerchantIdAndActiveTrue(productId, merchantId)
            .orElseThrow(() -> new NoSuchElementException("Active product unavailable"));
        if (!productId.equals(product.getId()) || !Objects.equals(merchantId, product.getMerchantId())
                || !product.isActive()) throw invalidPersistence();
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

    private static DraftReceipt scopedReceipt(InternalPriceDraft draft, UUID merchantId, UUID storeId) {
        var stored = receipt(draft);
        if (!Objects.equals(merchantId, stored.merchantId()) || !Objects.equals(storeId, stored.storeId())) {
            throw invalidPersistence();
        }
        return stored;
    }

    private static DraftReceipt exactReceipt(InternalPriceDraft draft, UUID merchantId, UUID storeId,
            UUID id, UUID productId, String currency, int digits, long amount, long version) {
        var stored = scopedReceipt(draft, merchantId, storeId);
        if (!id.equals(stored.id()) || !productId.equals(stored.productId())
                || !currency.equals(stored.currencyCode()) || digits != stored.minorDigits()
                || amount != stored.unitPriceMinor() || version != stored.version()) {
            throw invalidPersistence();
        }
        return stored;
    }

    private static IllegalStateException invalidPersistence() {
        return new IllegalStateException("Unverified draft persistence state");
    }

    private static DraftReceipt receipt(InternalPriceDraft draft) {
        if (draft == null || draft.getId() == null || draft.getMerchantId() == null
                || draft.getStoreId() == null || draft.getProductId() == null
                || draft.getCurrencyCode() == null || !draft.getCurrencyCode().matches("[A-Z]{3}")
                || draft.getMinorDigits() < 0 || draft.getMinorDigits() > 3 || draft.getUnitPriceMinor() <= 0
                || draft.getRowVersion() == null || draft.getRowVersion() < 0 || draft.getState() != State.DRAFT) {
            throw invalidPersistence();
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
