package com.ducami.auth.adapter.out.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "login_sessions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class LoginSessionEntity {
    @Id private UUID id;

    @Column(name = "user_id", nullable = false)
    private long userId;

    @Column(name = "refresh_digest", length = 64, nullable = false, unique = true)
    private String refreshDigest;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    public LoginSessionEntity(UUID id, long userId, String digest, Instant expiresAt) {
        this.id = id;
        this.userId = userId;
        this.refreshDigest = digest;
        this.expiresAt = expiresAt;
    }
}
