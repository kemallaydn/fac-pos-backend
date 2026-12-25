package com.fac.pos.user.dto.response;

import java.util.UUID;

public record CurrentUserResponse(UUID id, String displayName) {
    /** Shared response contract for /me and admitted password-session response. */
    public static boolean validDisplayName(String name) {
        return name != null && name.length() <= 160
            && name.chars().anyMatch(c -> !Character.isWhitespace(c)
                && !Character.isSpaceChar(c) && c != 0xfeff && !Character.isISOControl(c));
    }
}
