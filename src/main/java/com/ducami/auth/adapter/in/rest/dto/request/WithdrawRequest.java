package com.ducami.auth.adapter.in.rest.dto.request;

import jakarta.validation.constraints.NotBlank;

public record WithdrawRequest(
        @NotBlank
        String password
) {}
