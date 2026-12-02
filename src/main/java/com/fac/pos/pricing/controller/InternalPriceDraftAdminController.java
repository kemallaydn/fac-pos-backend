package com.fac.pos.pricing.controller;

import com.fac.pos.identity.adapter.CurrentPosIdentity;
import com.fac.pos.pricing.service.InternalPriceDraftService;
import com.fac.pos.pricing.service.InternalPriceDraftService.DraftReceipt;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Administrative INTERNAL price DRAFT ONLY, default OFF.
 * No API here can authorize a current price, tax, stock, quote or sale.
 */
@RestController
@RequestMapping("/api/v1/internal-price-drafts")
@ConditionalOnProperty(prefix = "fac.pos.pricing", name = "internal-draft-enabled",
    havingValue = "true")
public class InternalPriceDraftAdminController {
    private static final Set<String> CREATE_KEYS = Set.of(
        "merchantId", "storeId", "productId", "currencyCode",
        "minorDigits", "unitPriceMinor");
    private static final Set<String> REVISE_KEYS = Set.of(
        "merchantId", "storeId", "expectedVersion", "unitPriceMinor");
    private final CurrentPosIdentity identity;
    private final InternalPriceDraftService service;

    public InternalPriceDraftAdminController(CurrentPosIdentity identity,
            InternalPriceDraftService service) {
        this.identity = identity;
        this.service = service;
    }

    /** Create one unapproved admin draft; no silent retry or upsert. */
    @PostMapping
    public ResponseEntity<DraftView> create(Authentication auth,
            @RequestBody Map<String, Object> body) {
        keys(body, CREATE_KEYS);
        UUID merchant = uuid(body, "merchantId"), store = uuid(body, "storeId");
        UUID product = uuid(body, "productId");
        String currency = text(body, "currencyCode");
        int minorDigits = minorDigits(body);
        long price = decimal(body, "unitPriceMinor", false);
        String actor = identity.requireIdentityId(auth);
        return execute(HttpStatus.CREATED, () -> service.createDraft(actor, merchant,
            store, product, currency, minorDigits, price));
    }

    /** Exact store/product/currency DRAFT lookup; no global list or sale price. */
    @GetMapping
    public ResponseEntity<DraftView> findForProduct(Authentication auth,
            @RequestParam("merchantId") UUID merchantId,
            @RequestParam("storeId") UUID storeId,
            @RequestParam("productId") UUID productId,
            @RequestParam("currencyCode") String currencyCode) {
        String actor = identity.requireIdentityId(auth);
        return execute(HttpStatus.OK, () -> service.readDraftForProduct(
            actor, merchantId, storeId, productId, currencyCode));
    }

    /** Only the verified current OWNER/MANAGER scope may read an unpriced draft. */
    @GetMapping("/{draftId}")
    public ResponseEntity<DraftView> get(Authentication auth,
            @PathVariable("draftId") UUID draftId,
            @RequestParam("merchantId") UUID merchantId,
            @RequestParam("storeId") UUID storeId) {
        String actor = identity.requireIdentityId(auth);
        return execute(HttpStatus.OK, () ->
            service.readDraft(actor, merchantId, storeId, draftId));
    }

    /** Exact version compare-and-swap revision. Never changes scope/currency. */
    @PatchMapping("/{draftId}")
    public ResponseEntity<DraftView> revise(Authentication auth,
            @PathVariable("draftId") UUID draftId,
            @RequestBody Map<String, Object> body) {
        keys(body, REVISE_KEYS);
        UUID merchant = uuid(body, "merchantId"), store = uuid(body, "storeId");
        long expectedVersion = decimal(body, "expectedVersion", true);
        long nextAmount = decimal(body, "unitPriceMinor", false);
        String actor = identity.requireIdentityId(auth);
        return execute(HttpStatus.OK, () -> service.reviseDraft(
            actor, merchant, store, draftId, expectedVersion, nextAmount));
    }

    private static ResponseEntity<DraftView> execute(
            HttpStatus status, Supplier<DraftReceipt> operation) {
        try {
            return ResponseEntity.status(status).cacheControl(CacheControl.noStore())
                .body(view(operation.get()));
        } catch (NoSuchElementException missing) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Price draft unavailable");
        } catch (OptimisticLockingFailureException stale) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Price draft changed; reload current version");
        } catch (DataIntegrityViolationException duplicateOrConstraint) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Price draft conflict");
        } catch (IllegalArgumentException malformed) {
            throw invalid();
        }
    }

    private static DraftView view(DraftReceipt draft) {
        // Both version and amount are decimal TEXT: JS must never parse a 64-bit
        // server value through a lossy IEEE-754 number without deliberate checks.
        return new DraftView(draft.id(), draft.merchantId(), draft.storeId(),
            draft.productId(), draft.currencyCode(), draft.minorDigits(),
            Long.toString(draft.unitPriceMinor()), Long.toString(draft.version()),
            draft.state().name());
    }

    private static void keys(Map<String, Object> body, Set<String> required) {
        if (body == null || !body.keySet().equals(required)) throw invalid();
    }

    private static String text(Map<String, Object> body, String key) {
        Object value = body.get(key);
        if (!(value instanceof String textValue)) throw invalid();
        return textValue;
    }

    private static UUID uuid(Map<String, Object> body, String key) {
        String raw = text(body, key);
        try {
            var parsed = UUID.fromString(raw);
            if (!parsed.toString().equalsIgnoreCase(raw)) throw invalid();
            return parsed;
        } catch (IllegalArgumentException bad) {
            throw invalid();
        }
    }

    private static int minorDigits(Map<String, Object> body) {
        Object raw = body.get("minorDigits");
        if (!(raw instanceof Integer value) || value < 0 || value > 3) {
            throw invalid();
        }
        return value;
    }

    /** Exact positive unsigned long decimal or exact nonnegative version. */
    private static long decimal(Map<String, Object> body, String key,
            boolean allowZero) {
        String raw = text(body, key);
        String grammar = allowZero ? "(?:0|[1-9][0-9]{0,18})"
            : "[1-9][0-9]{0,18}";
        if (!raw.matches(grammar)) throw invalid();
        try {
            return Long.parseLong(raw);
        } catch (NumberFormatException overflow) {
            throw invalid();
        }
    }

    private static ResponseStatusException invalid() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST,
            "Invalid unapproved price draft request");
    }

    /** Administrative DRAFT-only output, NEVER a published sellable price. */
    public record DraftView(UUID id, UUID merchantId, UUID storeId,
            UUID productId, String currencyCode, int minorDigits,
            String unitPriceMinor, String version, String state) {}
}
