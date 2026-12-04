package com.ducami.auth.application.port.in;

import com.ducami.auth.application.port.in.command.SignUpCommand;

public interface SignUpUseCase {
    void signUp(SignUpCommand command);
}
