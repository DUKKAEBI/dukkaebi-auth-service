package com.ducami.auth.adapter.in.rest.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChangeNicknameRequest(
        @NotBlank
        @Size(min = 2, max = 12)
        String nickname
) {}
