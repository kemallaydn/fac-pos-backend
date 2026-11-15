package com.fac.pos.user.controller;

import com.fac.pos.identity.adapter.CurrentPosIdentity;
import com.fac.pos.user.dto.response.CurrentUserResponse;
import com.fac.pos.user.service.PosUserService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class CurrentPosUserController {
    private final CurrentPosIdentity identity;
    private final PosUserService users;

    public CurrentPosUserController(CurrentPosIdentity identity, PosUserService users) {
        this.identity = identity;
        this.users = users;
    }

    @GetMapping("/me")
    public CurrentUserResponse me(Authentication authentication) {
        return users.requireActiveUser(identity.requireIdentityId(authentication));
    }
}
