package com.ducami.auth.adapter.out.persistence.repository;

import com.ducami.auth.adapter.out.persistence.entity.LoginSessionEntity;
import com.ducami.auth.domain.model.UserRoleType;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface LoginSessionRepository extends JpaRepository<LoginSessionEntity, UUID> {
    Optional<LoginSessionEntity> findByRefreshDigest(String digest);

    @Modifying
    @Query(
            """
            update LoginSessionEntity s set s.refreshDigest=:next,s.expiresAt=:until
            where s.id=:id and s.refreshDigest=:previous and s.expiresAt>:now
            """)
    int rotate(UUID id, String previous, String next, Instant now, Instant until);

    @Query(
            """
            select ur.role from LoginSessionEntity s, UserRoleEntity ur
            where s.id=:sessionId and s.userId=:userId and s.expiresAt>:now
              and ur.userId=s.userId
            """)
    Set<UserRoleType> activeRoles(long userId, UUID sessionId, Instant now);

    @Modifying
    @Query("delete from LoginSessionEntity s where s.userId=:userId and s.id=:sessionId")
    void close(long userId, UUID sessionId);

    @Modifying
    @Query("delete from LoginSessionEntity s where s.userId=:userId")
    void closeAll(long userId);

    @Modifying
    @Query("delete from LoginSessionEntity s where s.userId=:userId and s.id<>:keepSessionId")
    void closeOthers(long userId, UUID keepSessionId);

    @Modifying
    @Query("delete from LoginSessionEntity s where s.expiresAt<=:now")
    void deleteExpired(Instant now);
}
