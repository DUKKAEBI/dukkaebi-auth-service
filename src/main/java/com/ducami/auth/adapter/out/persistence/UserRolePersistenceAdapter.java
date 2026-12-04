package com.ducami.auth.adapter.out.persistence;

import com.ducami.auth.adapter.out.persistence.entity.UserRoleEntity;
import com.ducami.auth.adapter.out.persistence.repository.UserRoleRepository;
import com.ducami.auth.application.port.out.UserRolePort;
import com.ducami.auth.domain.model.UserRole;
import com.ducami.auth.domain.model.UserRoleType;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class UserRolePersistenceAdapter implements UserRolePort {
    private final UserRoleRepository userRoleRepository;

    @Override
    public void assign(UserRole assignment) {
        userRoleRepository.save(new UserRoleEntity(assignment));
    }

    @Override
    public Set<UserRoleType> findRolesByUserId(long userId) {
        return userRoleRepository.findRolesByUserId(userId);
    }
}
