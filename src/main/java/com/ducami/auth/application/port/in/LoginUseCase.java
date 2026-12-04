package com.ducami.auth.application.port.in;

import com.ducami.auth.application.port.in.command.LoginCommand;
import com.ducami.auth.application.port.in.result.TokenResult;

public interface LoginUseCase {
    TokenResult login(LoginCommand command);
}
