package com.fac.pos.drafts.controller;

import com.fac.pos.drafts.model.IdentityDraftCommand;
import com.fac.pos.drafts.model.IdentityDraftResponse;
import com.fac.pos.drafts.service.IdentityDraftService;
import com.fac.pos.identity.adapter.CurrentPosIdentity;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Deliberately NON-FINANCIAL endpoints. No sale/payment/receipt routes.
 * A JWT and trusted terminal are checked by the service on EVERY operation.
 */
@RestController
@RequestMapping("/api/v1/identity-drafts")
public class IdentityDraftController {
    private final CurrentPosIdentity principal;
    private final IdentityDraftService drafts;
    private final ObjectMapper mapper;

    public IdentityDraftController(CurrentPosIdentity principal, IdentityDraftService drafts,
            ObjectMapper mapper) {
        this.principal = principal;
        this.drafts = drafts;
        this.mapper = mapper;
    }

    @PostMapping
    public IdentityDraftResponse create(Authentication authentication, @RequestBody JsonNode body) {
        return drafts.create(principal.requireIdentityId(authentication), strict(body));
    }

    @PutMapping("/{id}")
    public IdentityDraftResponse update(Authentication authentication, @PathVariable UUID id,
            @RequestBody JsonNode body) {
        IdentityDraftCommand command = strict(body);
        if (command.draftId() == null || !command.draftId().equals(id)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Draft id mismatch");
        }
        return drafts.update(principal.requireIdentityId(authentication), command);
    }

    /** Discard only an owned nonmonetary draft at the exact saved revision. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(Authentication authentication, @PathVariable UUID id,
            @RequestParam UUID merchantId, @RequestParam UUID storeId,
            @RequestParam UUID terminalId, @RequestParam int expectedVersion) {
        drafts.delete(principal.requireIdentityId(authentication),
            merchantId, storeId, terminalId, id, expectedVersion);
    }

    @GetMapping
    public com.fac.pos.drafts.model.IdentityDraftHistoryResponse historyPage(
            Authentication authentication, @RequestParam UUID merchantId,
            @RequestParam UUID storeId, @RequestParam UUID terminalId,
            @RequestParam(defaultValue = "10") int limit,
            @RequestParam(required = false) String beforeUpdatedAt,
            @RequestParam(required = false) UUID beforeDraftId) {
        if (beforeUpdatedAt == null && beforeDraftId == null) {
            return history(authentication, merchantId, storeId, terminalId, limit);
        }
        return drafts.historyBefore(principal.requireIdentityId(authentication),
            merchantId, storeId, terminalId, limit, beforeUpdatedAt, beforeDraftId);
    }

    public com.fac.pos.drafts.model.IdentityDraftHistoryResponse history(
            Authentication authentication, @RequestParam UUID merchantId,
            @RequestParam UUID storeId, @RequestParam UUID terminalId,
            @RequestParam(defaultValue = "10") int limit) {
        return drafts.history(principal.requireIdentityId(authentication),
            merchantId, storeId, terminalId, limit);
    }

    @GetMapping("/recent")
    public IdentityDraftResponse latest(Authentication authentication,
            @RequestParam UUID merchantId, @RequestParam UUID storeId, @RequestParam UUID terminalId) {
        return drafts.latest(principal.requireIdentityId(authentication), merchantId, storeId, terminalId);
    }

    @GetMapping("/{id}")
    public IdentityDraftResponse get(Authentication authentication, @PathVariable UUID id,
            @RequestParam UUID merchantId, @RequestParam UUID storeId, @RequestParam UUID terminalId) {
        return drafts.get(principal.requireIdentityId(authentication), merchantId, storeId, terminalId, id);
    }

    private IdentityDraftCommand strict(JsonNode body) {
        try {
            if (body == null || !body.isObject()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Draft object required");
            }
            // A forged price/total/tax, even nested, must never be silently ignored.
            ObjectMapper strict = mapper.copy()
                .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, true);
            return strict.treeToValue(body, IdentityDraftCommand.class);
        } catch (JsonProcessingException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown or malformed draft fields");
        }
    }
}
