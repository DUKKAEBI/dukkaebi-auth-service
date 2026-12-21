package com.ducami.auth.adapter.in.rest.dto.request;

import jakarta.validation.constraints.NotBlank;

public record RefreshTokenRequest(
        @NotBlank
        String token
) {
    @Override
    public String toString() {
        return "RefreshTokenRequest[redacted]";
    }
}
