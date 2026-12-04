package com.ducami.auth.application.port.out;

public interface AuthMailPort {
    void verification(String email, String code);

    void loginId(String email, String loginId);

    void reset(String email, String token);
}
