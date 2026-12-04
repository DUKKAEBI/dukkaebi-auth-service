package com.ducami.auth.adapter.out.persistence.repository;

import com.ducami.auth.adapter.out.persistence.entity.UserRoleEntity;
import com.ducami.auth.domain.model.UserRoleType;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface UserRoleRepository extends JpaRepository<UserRoleEntity, Long> {
    @Query("select ur.role from UserRoleEntity ur where ur.userId=:userId")
    Set<UserRoleType> findRolesByUserId(long userId);
}
