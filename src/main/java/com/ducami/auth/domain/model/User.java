package com.ducami.auth.domain.model;

import static java.util.Objects.requireNonNull;

import java.time.Instant;
import java.util.Locale;

public record User(
        Long id,
        String loginId,
        String nickname,
        String email,
        String password,
        Instant createdAt,
        Instant updatedAt) {

    public User {
        requireNonNull(loginId);
        requireNonNull(nickname);
        requireNonNull(email);
        requireNonNull(password);
        requireNonNull(createdAt);
        requireNonNull(updatedAt);
    }

    public static User register(
            String loginId, String nickname, String email, String password, Instant now) {
        return new User(null, loginId, nickname, normalizeEmail(email), password, now, now);
    }

    public static String normalizeEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }
}
