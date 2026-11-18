package com.fac.pos.authorization.controller;

import com.fac.pos.authorization.dto.response.CurrentPosContextResponse;
import com.fac.pos.authorization.service.CurrentPosContextService;
import com.fac.pos.identity.adapter.CurrentPosIdentity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Only reads scopes for the currently verified principal, no client tenant IDs. */
@RestController
@RequestMapping("/api/v1/auth")
public class CurrentPosContextController {
    private final CurrentPosIdentity identity;
    private final CurrentPosContextService contexts;

    public CurrentPosContextController(
            CurrentPosIdentity identity, CurrentPosContextService contexts) {
        this.identity = identity;
        this.contexts = contexts;
    }

    @GetMapping("/context")
    public CurrentPosContextResponse context(Authentication authentication) {
        return contexts.forVerifiedIdentity(identity.requireIdentityId(authentication));
    }
}
