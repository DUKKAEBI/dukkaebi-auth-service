package com.ducami.auth.adapter.in.rest.dto.request;

import com.ducami.auth.application.port.in.command.SignUpCommand;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record SignUpRequest(
        @NotBlank
        @Size(min = 4, max = 20)
        String loginId,
        @NotBlank
        @Size(min = 8)
        String password,
        @NotBlank
        @Size(min = 2, max = 12)
        String nickname,
        @NotBlank
        @Email
        @Size(max = 254)
        String email,
        @NotBlank
        String verificationToken,
        @NotNull
        @AssertTrue
        Boolean privacyConsent,
        @NotNull
        @AssertTrue
        Boolean ageConfirmed
) {
    public SignUpCommand toCommand() {
        return new SignUpCommand(
                loginId,
                password,
                nickname,
                email,
                verificationToken,
                privacyConsent,
                ageConfirmed);
    }
}
