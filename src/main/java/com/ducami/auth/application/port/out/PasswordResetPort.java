package com.ducami.auth.application.port.out;

import java.time.Instant;
import java.util.Optional;

public interface PasswordResetPort {
    void saveReset(long userId, String digest, Instant until);

    Optional<Long> findOwner(String digest);

    boolean consume(long userId, String digest, Instant now);
}
