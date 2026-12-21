package com.ducami.auth.application.port.out;

import com.ducami.auth.domain.model.UserRoleType;
import java.util.Set;
import java.util.UUID;

public interface AccessTokenPort {
    String createAccessToken(long userId, Set<UserRoleType> roles, UUID sessionId);
}
