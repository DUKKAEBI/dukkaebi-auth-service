package com.ducami.auth.adapter.in.rest.dto.response;

import com.ducami.auth.application.port.in.result.UserResult;
import com.ducami.auth.domain.model.UserRoleType;
import java.time.Instant;
import java.util.List;

public record UserResponse(
        long id,
        String loginId,
        String nickname,
        String email,
        List<UserRoleType> roles,
        UserRoleType role,
        Instant createdAt,
        Instant updatedAt) {
    public static UserResponse from(UserResult user) {
        var roles = user.roles().stream().sorted().toList();
        return new UserResponse(
                user.id(),
                user.loginId(),
                user.nickname(),
                user.email(),
                roles,
                UserRoleType.primary(user.roles()),
                user.createdAt(),
                user.updatedAt());
    }
}
