package com.ducami.auth.application.port.in.result;

import com.ducami.auth.domain.model.User;
import com.ducami.auth.domain.model.UserRoleType;
import java.time.Instant;
import java.util.Set;

public record UserResult(
        long id,
        String loginId,
        String nickname,
        String email,
        Set<UserRoleType> roles,
        Instant createdAt,
        Instant updatedAt) {
    public static UserResult from(User user, Set<UserRoleType> roles) {
        return new UserResult(
                user.id(),
                user.loginId(),
                user.nickname(),
                user.email(),
                Set.copyOf(roles),
                user.createdAt(),
                user.updatedAt());
    }
}
