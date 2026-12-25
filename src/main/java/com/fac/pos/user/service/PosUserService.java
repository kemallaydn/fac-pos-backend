package com.fac.pos.user.service;

import com.fac.pos.user.dto.response.CurrentUserResponse;
import com.fac.pos.user.entity.PosUser;
import com.fac.pos.user.repository.PosUserRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * A valid identity-login session does not automatically grant FAC POS access.
 * POS membership must be provisioned and active separately.
 */
@Service
public class PosUserService {
    private final PosUserRepository users;

    public PosUserService(PosUserRepository users) {
        this.users = users;
    }

    @Transactional(readOnly = true)
    public CurrentUserResponse requireActiveUser(String verifiedIdentityId) {
        if (verifiedIdentityId == null || verifiedIdentityId.isBlank()) {
            throw new AccessDeniedException("POS access denied");
        }
        PosUser user = users.findByIdentityIdAndActiveTrue(verifiedIdentityId)
            .orElseThrow(() -> new AccessDeniedException("POS access denied"));
        if (user.getId() == null || !user.isActive() || !verifiedIdentityId.equals(user.getIdentityId())
                || !CurrentUserResponse.validDisplayName(user.getDisplayName())) {
            throw new AccessDeniedException("POS access denied");
        }
        return new CurrentUserResponse(user.getId(), user.getDisplayName());
    }
}
