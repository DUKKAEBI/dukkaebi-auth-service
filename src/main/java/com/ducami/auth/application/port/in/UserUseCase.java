package com.ducami.auth.application.port.in;

import com.ducami.auth.application.port.in.result.UserResult;
import java.util.UUID;

public interface UserUseCase {
    UserResult getUser(long userId);

    void changeNickname(long userId, String nickname);

    void changeEmail(long userId, String email, String proof);

    void changePassword(long userId, UUID session, String currentPassword, String newPassword);

    void withdraw(long userId, String password);
}
