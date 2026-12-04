package com.ducami.auth.application.port.out;

import java.time.Instant;

public interface EmailChallengePort {
    void replaceCode(String email, String digest, Instant until);

    boolean verifyCode(String email, String digest, String proof, Instant now);

    boolean consumeProof(String email, String digest, Instant now);

    void deleteByEmail(String email);
}
