package com.ducami.auth.application.port.in;

public interface AuthRecoveryUseCase {
    void findLoginId(String email);

    void requestReset(String loginId, String email);

    void reset(String token, String password);
}
