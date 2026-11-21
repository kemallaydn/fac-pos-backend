package com.fac.pos.terminal.controller;

import com.fac.pos.identity.adapter.CurrentPosIdentity;
import com.fac.pos.terminal.dto.response.EligibleTerminalResponse;
import com.fac.pos.terminal.service.EligibleTerminalService;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** No provisioning or activation. Read-only identifiers validated for this user/store. */
@RestController
@RequestMapping("/api/v1/terminals")
public class EligibleTerminalController {
    private final CurrentPosIdentity identity;
    private final EligibleTerminalService terminals;

    public EligibleTerminalController(CurrentPosIdentity identity, EligibleTerminalService terminals) {
        this.identity = identity;
        this.terminals = terminals;
    }

    @GetMapping("/eligible")
    public EligibleTerminalResponse eligible(Authentication authentication,
            @RequestParam UUID merchantId, @RequestParam UUID storeId) {
        return terminals.eligible(identity.requireIdentityId(authentication), merchantId, storeId);
    }
}
