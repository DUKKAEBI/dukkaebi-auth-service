package com.ducami.auth.adapter.in.rest.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PasswordResetLinkRequest(
        @NotBlank
        String loginId,
        @NotBlank
        @Email
        @Size(max = 254)
        String email
) {}
