package com.fac.pos.identity.dto.response;

import com.fac.pos.user.dto.response.CurrentUserResponse;
import java.time.Instant;

/** Short-lived in-memory access token only. Never return refresh token here. */
public record PosPasswordLoginResponse(
    String accessToken,
    Instant accessTokenExpiresAt,
    CurrentUserResponse user
) {}
