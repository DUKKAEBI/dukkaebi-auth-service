package com.ducami.auth.application.port.out;

import com.ducami.auth.domain.model.UserRoleType;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface LoginSessionPort {
    record Session(UUID id, long userId) {}

    void open(UUID sessionId, long userId, String refreshDigest, Instant expiresAt);

    Optional<Session> findByRefreshDigest(String digest);

    boolean rotate(UUID sessionId, String previous, String next, Instant now, Instant until);

    Set<UserRoleType> activeRoles(long userId, UUID sessionId, Instant now);

    void close(long userId, UUID sessionId);

    void closeAll(long userId);

    void closeOthers(long userId, UUID keepSessionId);
}
