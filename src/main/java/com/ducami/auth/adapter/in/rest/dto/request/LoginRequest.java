package com.ducami.auth.adapter.in.rest.dto.request;

import com.ducami.auth.application.port.in.command.LoginCommand;
import jakarta.validation.constraints.NotBlank;

public record LoginRequest(
        @NotBlank
        String loginId,
        @NotBlank
        String password
) {
    public LoginCommand toCommand() {
        return new LoginCommand(loginId, password);
    }
}
