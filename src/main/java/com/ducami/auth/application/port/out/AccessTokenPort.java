package com.ducami.auth.application.port.out;

import com.ducami.auth.domain.model.UserRoleType;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

public interface AccessTokenPort {
    String issue(long userId, Set<UserRoleType> roles, UUID sessionId, Instant now);
}
