package com.fac.pos.catalog.controller;

import com.fac.pos.catalog.service.InternalUnitDefinitionProposalService;
import com.fac.pos.catalog.service.InternalUnitDefinitionProposalService.UnitProposalPage;
import com.fac.pos.catalog.service.InternalUnitDefinitionProposalService.UnitProposalReceipt;
import com.fac.pos.identity.adapter.CurrentPosIdentity;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Privileged read-only PROPOSED_UNVERIFIED merchant unit definitions.
 * No certified measurements, conversions, stock balance or price authority.
 */
@RestController
@RequestMapping("/api/v1/internal-unit-proposals")
@ConditionalOnProperty(prefix = "fac.pos.catalog",
    name = "internal-unit-proposal-enabled", havingValue = "true")
public class InternalUnitProposalReadController {
    private final CurrentPosIdentity identity;
    private final InternalUnitDefinitionProposalService proposals;

    public InternalUnitProposalReadController(CurrentPosIdentity identity,
            InternalUnitDefinitionProposalService proposals) {
        this.identity = identity;
        this.proposals = proposals;
    }

    @GetMapping
    public ResponseEntity<UnitProposalPage> list(
            Authentication authentication,
            @RequestParam("merchantId") UUID merchantId,
            @RequestParam("storeId") UUID storeId,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "limit", defaultValue = "20") int limit) {
        if (page < 0 || page > 1000 || limit < 1 || limit > 50) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Invalid unverified unit proposal page");
        }
        String actor = identity.requireIdentityId(authentication);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .body(proposals.listProposals(actor, merchantId, storeId, page, limit));
    }

    @GetMapping("/{id}")
    public ResponseEntity<UnitProposalReceipt> read(
            Authentication authentication,
            @RequestParam("merchantId") UUID merchantId,
            @RequestParam("storeId") UUID storeId,
            @PathVariable("id") UUID id) {
        String actor = identity.requireIdentityId(authentication);
        try {
            return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(proposals.readProposal(actor, merchantId, storeId, id));
        } catch (NoSuchElementException unavailable) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Unit proposal unavailable");
        }
    }
}
