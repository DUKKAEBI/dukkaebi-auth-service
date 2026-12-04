package com.ducami.auth.application.port.out;

import com.ducami.auth.domain.model.User;
import java.util.Optional;

public interface LoadUserPort {
    Optional<User> findByLoginIdForUpdate(String loginId);

    Optional<User> findByLoginId(String loginId);

    Optional<User> findByEmail(String email);

    Optional<User> findById(long id);

    Optional<User> findByIdForUpdate(long id);

    boolean existsByNickname(String nickname);
}
