package com.ducami.auth.application.port.out;

import com.ducami.auth.domain.model.User;

public interface SaveUserPort {
    User save(User user);

    void changeNickname(long id, String nickname);

    void changeEmail(long id, String email);

    void changePassword(long id, String passwordHash);

    void delete(long id);
}
