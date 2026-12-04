package com.ducami.auth.adapter.out.persistence.entity;

import com.ducami.auth.common.persistence.BaseEntity;
import com.ducami.auth.domain.model.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@Table(name = "users")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserEntity extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "login_id", length = 20, nullable = false, unique = true, updatable = false)
    private String loginId;

    @Column(length = 48, nullable = false, unique = true)
    private String nickname;

    @Column(length = 254, nullable = false, unique = true)
    private String email;

    @Column(name = "password_hash", nullable = false, columnDefinition = "text")
    private String passwordHash;

    @Column(name = "consent_at", nullable = false, updatable = false)
    private Instant consentAt;

    @Column(name = "reset_digest", length = 64)
    private String resetDigest;

    @Column(name = "reset_until")
    private Instant resetUntil;

    public UserEntity(User user) {
        loginId = user.loginId();
        nickname = user.nickname();
        email = user.email();
        passwordHash = user.password();
        consentAt = user.createdAt();
    }

    public User toDomain() {
        return new User(id, loginId, nickname, email, passwordHash, getCreatedAt(), getUpdatedAt());
    }

    public void changeNickname(String nickname) {
        this.nickname = nickname;
    }

    public void changeEmail(String email) {
        this.email = email;
        clearReset();
    }

    public void changePassword(String passwordHash) {
        this.passwordHash = passwordHash;
        clearReset();
    }

    public void requestReset(String digest, Instant until) {
        resetDigest = digest;
        resetUntil = until;
    }

    private void clearReset() {
        resetDigest = null;
        resetUntil = null;
    }
}
