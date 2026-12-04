package com.ducami.auth.adapter.out.persistence.repository;

import com.ducami.auth.adapter.out.persistence.entity.UserEntity;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface UserRepository extends JpaRepository<UserEntity, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from UserEntity u where u.loginId=:loginId")
    Optional<UserEntity> findByLoginIdForUpdate(String loginId);

    Optional<UserEntity> findByLoginId(String loginId);

    Optional<UserEntity> findByEmail(String email);

    boolean existsByNickname(String nickname);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from UserEntity u where u.id=:id")
    Optional<UserEntity> findByIdForUpdate(long id);

    @Query("select u.id from UserEntity u where u.resetDigest=:digest")
    Optional<Long> findResetOwner(String digest);

    @Modifying
    @Query(
            "update UserEntity u set u.resetDigest=null,u.resetUntil=null where u.id=:id and u.resetDigest=:digest and u.resetUntil>:now")
    int consumeReset(long id, String digest, Instant now);

    @Modifying
    @Query("update UserEntity u set u.resetDigest=null,u.resetUntil=null where u.resetUntil<=:now")
    int clearExpiredResets(Instant now);
}
