package com.fac.pos.audit.controller;

import com.fac.pos.audit.dto.response.OwnerAuditHistoryResponse;
import com.fac.pos.audit.service.OwnerAuditHistoryService;
import com.fac.pos.identity.adapter.CurrentPosIdentity;
import java.time.Instant;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** OWNER-only, strictly read-only nonfinancial audit projection. */
@RestController
@RequestMapping("/api/v1/merchants")
public class OwnerAuditHistoryController {
    private final CurrentPosIdentity identities;
    private final OwnerAuditHistoryService history;

    public OwnerAuditHistoryController(CurrentPosIdentity identities,
            OwnerAuditHistoryService history) {
        this.identities = identities;
        this.history = history;
    }

    @GetMapping("/{merchantId}/audit-events")
    public ResponseEntity<OwnerAuditHistoryResponse> list(Authentication authentication,
            @PathVariable UUID merchantId,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant beforeAt,
            @RequestParam(required = false) UUID beforeId,
            @RequestParam(defaultValue = "20") int limit) {
        var page = history.list(identities.requireIdentityId(authentication),
            merchantId, beforeAt, beforeId, limit);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(page);
    }
}
