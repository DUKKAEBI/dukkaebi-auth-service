package com.ducami.auth.application.service;

import static com.ducami.auth.domain.exception.AuthStatusCode.RESET_INVALID;

import com.ducami.auth.application.auth.CredentialTokens;
import com.ducami.auth.application.port.in.AuthRecoveryUseCase;
import com.ducami.auth.application.port.out.AuthMailPort;
import com.ducami.auth.application.port.out.LoadUserPort;
import com.ducami.auth.application.port.out.PasswordResetPort;
import com.ducami.auth.application.port.out.RefreshTokenPort;
import com.ducami.auth.application.port.out.SaveUserPort;
import com.ducami.auth.domain.model.User;
import java.time.Clock;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class AuthRecoveryService implements AuthRecoveryUseCase {
    private final LoadUserPort loadUserPort;
    private final SaveUserPort saveUserPort;
    private final PasswordResetPort passwordResetPort;
    private final RefreshTokenPort refreshTokenPort;
    private final AuthMailPort authMailPort;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    @Override
    public void findLoginId(String email) {
        loadUserPort
                .findByEmail(User.normalizeEmail(email))
                .ifPresent(user -> authMailPort.loginId(user.email(), user.loginId()));
    }

    @Override
    public void requestReset(String loginId, String address) {
        String email = User.normalizeEmail(address);
        loadUserPort
                .findByLoginIdForUpdate(loginId)
                .filter(user -> user.email().equals(email))
                .ifPresent(user -> {
                    var token = CredentialTokens.randomToken();
                    passwordResetPort.saveReset(
                            user.id(),
                            CredentialTokens.digest(token),
                            clock.instant().plus(Duration.ofMinutes(30)));
                    authMailPort.reset(email, token);
                });
    }

    @Override
    public void reset(String token, String nextPassword) {
        String digest = CredentialTokens.digest(token);
        var user =
                passwordResetPort
                        .findOwner(digest)
                        .flatMap(loadUserPort::findByIdForUpdate)
                        .orElseThrow(RESET_INVALID::failure);
        if (!passwordResetPort.consume(user.id(), digest, clock.instant())) {
            throw RESET_INVALID.failure();
        }
        saveUserPort.changePassword(user.id(), passwordEncoder.encode(nextPassword));
        refreshTokenPort.closeAll(user.id());
    }
}
