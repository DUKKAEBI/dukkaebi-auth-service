package com.ducami.auth.adapter.out.persistence.repository;

import com.ducami.auth.adapter.out.persistence.entity.EmailChallengeEntity;
import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface EmailChallengeRepository extends JpaRepository<EmailChallengeEntity, String> {
    @Modifying
    @Query(
            value =
                    """
                    insert into email_challenges(email, code_digest, expires_at) values (:email, :digest, :until)
                    on conflict (email) do update set code_digest=excluded.code_digest,
                                                      proof_digest=null, expires_at=excluded.expires_at
                    """,
            nativeQuery = true)
    void replaceCode(String email, String digest, Instant until);

    @Modifying
    @Query(
            """
            update EmailChallengeEntity e set e.codeDigest=null,e.proofDigest=:proof
            where e.email=:email and e.codeDigest=:digest and e.expiresAt>:now
            """)
    int verify(String email, String digest, String proof, Instant now);

    @Modifying
    @Query(
            "delete from EmailChallengeEntity e where e.email=:email and e.proofDigest=:digest and e.expiresAt>:now")
    int consume(String email, String digest, Instant now);

    @Modifying
    @Query("delete from EmailChallengeEntity e where e.email=:email")
    void deleteForEmail(String email);

    @Modifying
    @Query("delete from EmailChallengeEntity e where e.expiresAt<=:now")
    void deleteExpired(Instant now);
}
