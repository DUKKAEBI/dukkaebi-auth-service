package com.ducami.auth.application.port.out;

import com.ducami.auth.domain.model.UserRole;
import com.ducami.auth.domain.model.UserRoleType;
import java.util.Set;

public interface UserRolePort {
    Set<Long> claimChangedUsers();

    void assign(UserRole assignment);

    Set<UserRoleType> findRolesByUserId(long userId);
}
