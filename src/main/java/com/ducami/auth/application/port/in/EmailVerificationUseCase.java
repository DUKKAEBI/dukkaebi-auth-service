package com.ducami.auth.application.port.in;

public interface EmailVerificationUseCase {
    void sendCode(String email);

    String verifyCode(String email, String code);
}
