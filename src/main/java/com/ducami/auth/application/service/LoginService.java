package com.ducami.auth.application.service;

import static com.ducami.auth.domain.exception.AuthStatusCode.CREDENTIALS_INVALID;

import com.ducami.auth.application.port.in.LoginUseCase;
import com.ducami.auth.application.port.in.command.LoginCommand;
import com.ducami.auth.application.port.in.result.TokenResult;
import com.ducami.auth.application.port.out.LoadUserPort;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class LoginService implements LoginUseCase {
    private final LoadUserPort loadUserPort;
    private final PasswordEncoder passwordEncoder;
    private final LoginSessionService loginSessionService;

    @Override
    @Transactional
    public TokenResult login(LoginCommand command) {
        var user =
                loadUserPort
                        .findByLoginIdForUpdate(command.loginId())
                        .orElseThrow(CREDENTIALS_INVALID::failure);
        if (!passwordEncoder.matches(command.password(), user.password())) {
            throw CREDENTIALS_INVALID.failure();
        }
        return loginSessionService.open(user);
    }
}
