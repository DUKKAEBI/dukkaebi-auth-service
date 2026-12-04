package com.ducami.auth.domain.model;

import java.util.Set;

public enum UserRoleType {
    MEMBER,
    ADMIN;

    /** Compatibility value for clients that read a single role. */
    public static UserRoleType primary(Set<UserRoleType> roles) {
        if (roles.contains(ADMIN)) {
            return ADMIN;
        }
        return roles.stream()
                .min(java.util.Comparator.naturalOrder())
                .orElseThrow(() -> new IllegalArgumentException("At least one role is required"));
    }
}
