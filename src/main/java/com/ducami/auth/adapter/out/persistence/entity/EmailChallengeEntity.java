package com.ducami.auth.adapter.out.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "email_challenges")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EmailChallengeEntity {
    @Id
    @Column(length = 254)
    private String email;

    @Column(name = "code_digest", length = 64)
    private String codeDigest;

    @Column(name = "proof_digest", length = 64)
    private String proofDigest;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;
}
