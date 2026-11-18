package com.fac.pos.identity.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** No open registration, tenant identifier, or client-supplied identity ID. */
public record PosPasswordLoginRequest(
    @NotBlank @Email @Size(max = 254) String email,
    @NotBlank @Size(max = 256) String password
) {}
