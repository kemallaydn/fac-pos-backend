package com.fac.pos.user.dto.response;

import java.util.UUID;

public record CurrentUserResponse(UUID id, String displayName) {}
