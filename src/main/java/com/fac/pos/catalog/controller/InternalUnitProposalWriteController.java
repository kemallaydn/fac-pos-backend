package com.fac.pos.catalog.controller;

import com.fac.pos.catalog.entity.InternalUnitDefinitionProposal.Dimension;
import com.fac.pos.catalog.service.InternalUnitDefinitionProposalService;
import com.fac.pos.catalog.service.InternalUnitDefinitionProposalService.UnitProposalReceipt;
import com.fac.pos.identity.adapter.CurrentPosIdentity;
import java.math.BigInteger;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataIntegrityViolationException;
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
 * Append unapproved operator-suggested unit identity ONLY.
 * No conversion, calibrated measurement, sellable stock or cashier authority.
 */
@RestController
@RequestMapping("/api/v1/internal-unit-proposals")
@ConditionalOnProperty(prefix = "fac.pos.catalog",
    name = "internal-unit-proposal-enabled", havingValue = "true")
public class InternalUnitProposalWriteController {
    private static final Set<String> FIELDS = Set.of(
        "merchantId", "storeId", "unitCode", "dimension", "proposedFractionalDigits");

    private final CurrentPosIdentity identity;
    private final InternalUnitDefinitionProposalService proposals;

    public InternalUnitProposalWriteController(CurrentPosIdentity identity,
            InternalUnitDefinitionProposalService proposals) {
        this.identity = identity;
        this.proposals = proposals;
    }

    @PostMapping
    public ResponseEntity<UnitProposalReceipt> propose(
            Authentication authentication, @RequestBody Map<String, Object> body) {
        if (body == null || !body.keySet().equals(FIELDS)) throw invalid();
        try {
            UUID merchantId = UUID.fromString(text(body.get("merchantId")));
            UUID storeId = UUID.fromString(text(body.get("storeId")));
            String code = text(body.get("unitCode"));
            Dimension dimension = Dimension.valueOf(text(body.get("dimension")));
            int digits = digits(body.get("proposedFractionalDigits"));
            String actor = identity.requireIdentityId(authentication);
            UnitProposalReceipt receipt = proposals.propose(
                actor, merchantId, storeId, code, dimension, digits);
            return ResponseEntity.status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore()).body(receipt);
        } catch (IllegalArgumentException badInput) {
            throw invalid();
        } catch (DataIntegrityViolationException duplicate) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Unit code proposal already exists");
        }
    }

    private static String text(Object input) {
        if (!(input instanceof String value)) throw invalid();
        return value;
    }

    /** Do not silently round numbers supplied in malformed JSON. */
    private static int digits(Object input) {
        final int digitCount;
        if (input instanceof Integer value) {
            digitCount = value;
        } else if (input instanceof Long value) {
            if (value < 0 || value > 6) throw invalid();
            digitCount = Math.toIntExact(value);
        } else if (input instanceof BigInteger value) {
            if (value.signum() < 0 || value.compareTo(BigInteger.valueOf(6)) > 0) {
                throw invalid();
            }
            digitCount = value.intValueExact();
        } else {
            throw invalid();
        }
        if (digitCount < 0 || digitCount > 6) throw invalid();
        return digitCount;
    }

    private static ResponseStatusException invalid() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST,
            "Invalid unverified unit proposal");
    }
}
