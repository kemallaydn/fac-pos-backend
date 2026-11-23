package com.fac.pos.authorization.controller;

import com.fac.pos.authorization.dto.response.OperatorRosterResponse;
import com.fac.pos.authorization.service.OperatorRosterService;
import com.fac.pos.identity.adapter.CurrentPosIdentity;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Verified OWNER-only staff listing: no write, finance or identity endpoints. */
@RestController
@RequestMapping("/api/v1/merchants")
public class OperatorRosterController {
    private final CurrentPosIdentity identities;
    private final OperatorRosterService rosters;

    public OperatorRosterController(CurrentPosIdentity identities, OperatorRosterService rosters) {
        this.identities = identities;
        this.rosters = rosters;
    }

    @GetMapping("/{merchantId}/operators")
    public ResponseEntity<OperatorRosterResponse> list(Authentication authentication,
            @PathVariable UUID merchantId,
            @RequestParam(required = false) UUID afterUserId,
            @RequestParam(defaultValue = "20") int limit) {
        var roster = rosters.list(identities.requireIdentityId(authentication),
            merchantId, afterUserId, limit);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(roster);
    }
}
