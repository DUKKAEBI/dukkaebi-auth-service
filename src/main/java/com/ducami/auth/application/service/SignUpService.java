package com.ducami.auth.application.service;

import com.ducami.auth.application.port.in.SignUpUseCase;
import com.ducami.auth.application.port.in.command.SignUpCommand;
import com.ducami.auth.application.port.out.SaveUserPort;
import com.ducami.auth.application.port.out.UserRolePort;
import com.ducami.auth.domain.model.User;
import com.ducami.auth.domain.model.UserRole;
import com.ducami.auth.domain.model.UserRoleType;
import com.ducami.common.core.exception.CommonStatusCode;
import com.ducami.common.core.exception.DomainException;
import java.time.Clock;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SignUpService implements SignUpUseCase {
    private final SaveUserPort saveUserPort;
    private final UserRolePort userRolePort;
    private final EmailVerificationService emailVerificationService;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    @Override
    @Transactional
    public void signUp(SignUpCommand command) {
        if (!command.privacyConsent() || !command.ageConfirmed()) {
            throw DomainException.of(CommonStatusCode.INVALID_INPUT);
        }
        String email = User.normalizeEmail(command.email());
        emailVerificationService.consumeProof(email, command.verificationToken());
        var user =
                User.register(
                        command.loginId(),
                        command.nickname(),
                        email,
                        passwordEncoder.encode(command.password()),
                        clock.instant());
        var saved = saveUserPort.save(user);
        userRolePort.assign(new UserRole(saved.id(), UserRoleType.MEMBER));
    }
}
