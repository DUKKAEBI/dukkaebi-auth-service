package com.ducami.auth.domain.model;

import static java.util.Objects.requireNonNull;

public record UserRole(long userId, UserRoleType role) {
    public UserRole {
        requireNonNull(role);
    }
}
