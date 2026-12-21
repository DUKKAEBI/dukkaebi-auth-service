package com.ducami.auth.adapter.out.persistence;

import com.ducami.auth.adapter.out.persistence.entity.UserRoleEntity;
import com.ducami.auth.adapter.out.persistence.repository.UserRoleRepository;
import com.ducami.auth.application.port.out.UserRolePort;
import com.ducami.auth.domain.model.UserRole;
import com.ducami.auth.domain.model.UserRoleType;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class UserRolePersistenceAdapter implements UserRolePort {
    private final UserRoleRepository userRoleRepository;
    private final JdbcClient jdbc;

    @Override
    public Set<Long> claimChangedUsers() {
        return jdbc.sql(
                        """
                        UPDATE users SET roles_changed = false
                        WHERE id IN (
                            SELECT id FROM users WHERE roles_changed
                            ORDER BY id LIMIT 64 FOR UPDATE SKIP LOCKED
                        )
                        RETURNING id
                        """)
                .query(Long.class)
                .set();
    }

    @Override
    public void assign(UserRole assignment) {
        userRoleRepository.save(new UserRoleEntity(assignment));
    }

    @Override
    public Set<UserRoleType> findRolesByUserId(long userId) {
        return userRoleRepository.findRolesByUserId(userId);
    }
}
