package com.fac.pos.inventory.controller;

import com.fac.pos.identity.adapter.CurrentPosIdentity;
import com.fac.pos.inventory.entity.InternalStockCountProposal;
import com.fac.pos.inventory.service.InternalStockCountProposalService;
import com.fac.pos.inventory.service.InternalStockCountProposalService.Receipt;
import java.math.BigInteger;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Append one store-scoped UNVERIFIED count OBSERVATION for manager review.
 * This does not change a stock balance or authorize an inventory adjustment.
 */
@RestController
@RequestMapping("/api/v1/internal-stock-count-proposals")
@ConditionalOnProperty(prefix = "fac.pos.inventory",
    name = "stock-count-proposal-enabled", havingValue = "true")
public class InternalStockCountProposalWriteController {
    private static final Set<String> FIELDS = Set.of(
        "merchantId", "storeId", "productId", "unitProposalId", "quantityAtoms");

    private final CurrentPosIdentity identity;
    private final InternalStockCountProposalService proposals;

    public InternalStockCountProposalWriteController(CurrentPosIdentity identity,
            InternalStockCountProposalService proposals) {
        this.identity = identity;
        this.proposals = proposals;
    }

    @PostMapping
    public ResponseEntity<Receipt> propose(
            Authentication authentication, @RequestBody Map<String, Object> body) {
        if (body == null || !body.keySet().equals(FIELDS)) throw invalid();
        try {
            UUID merchantId = UUID.fromString(text(body.get("merchantId")));
            UUID storeId = UUID.fromString(text(body.get("storeId")));
            UUID productId = UUID.fromString(text(body.get("productId")));
            UUID unitProposalId = UUID.fromString(text(body.get("unitProposalId")));
            long quantityAtoms = atoms(body.get("quantityAtoms"));
            String actor = identity.requireIdentityId(authentication);
            Receipt receipt = proposals.propose(actor, merchantId, storeId,
                productId, unitProposalId, quantityAtoms);
            return ResponseEntity.status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore()).body(receipt);
        } catch (IllegalArgumentException invalidQuantityOrId) {
            throw invalid();
        } catch (NoSuchElementException missingProductOrUnit) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Product or unverified unit proposal unavailable");
        }
    }

    private static String text(Object input) {
        if (!(input instanceof String value)) throw invalid();
        return value;
    }

    /** Reject fractions, decimal strings and huge JSON integers; never round. */
    private static long atoms(Object input) {
        long count;
        if (input instanceof Integer value) {
            count = value.longValue();
        } else if (input instanceof Long value) {
            count = value;
        } else if (input instanceof BigInteger value) {
            if (value.compareTo(BigInteger.valueOf(
                    InternalStockCountProposal.MAX_QUANTITY_ATOMS)) > 0
                    || value.signum() < 0) throw invalid();
            count = value.longValueExact();
        } else {
            throw invalid();
        }
        if (count < 0 || count > InternalStockCountProposal.MAX_QUANTITY_ATOMS) {
            throw invalid();
        }
        return count;
    }

    private static ResponseStatusException invalid() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST,
            "Invalid unverified stock count observation");
    }
}
