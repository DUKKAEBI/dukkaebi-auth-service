package com.ducami.auth.application.port.out;

import com.ducami.auth.domain.model.UserRoleType;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface RefreshTokenPort {

    record Session(long userId, UUID id) {}

    void save(Session session, String digest, Set<UserRoleType> roles);

    Optional<Session> findByDigest(String digest);

    boolean rotate(
            Session session, String previousDigest, String nextDigest, Set<UserRoleType> roles);

    boolean isActive(long userId, UUID sessionId, Set<String> roles);

    void invalidateStaleRoles(long userId, Set<UserRoleType> roles);

    void close(long userId, UUID sessionId);

    void closeAll(long userId);

    void closeOthers(long userId, UUID keepSessionId);
}
