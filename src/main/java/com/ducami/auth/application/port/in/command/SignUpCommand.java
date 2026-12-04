package com.ducami.auth.application.port.in.command;

public record SignUpCommand(
        String loginId,
        String password,
        String nickname,
        String email,
        String verificationToken,
        boolean privacyConsent,
        boolean ageConfirmed) {}
