package com.ducami.auth.application.service;

import static com.ducami.auth.domain.exception.AuthStatusCode.SESSION_INVALID;

import com.ducami.auth.application.auth.CredentialTokens;
import com.ducami.auth.application.port.in.SessionUseCase;
import com.ducami.auth.application.port.in.result.TokenResult;
import com.ducami.auth.application.port.out.AccessTokenPort;
import com.ducami.auth.application.port.out.LoadUserPort;
import com.ducami.auth.application.port.out.LoginSessionPort;
import com.ducami.auth.application.port.out.UserRolePort;
import com.ducami.auth.domain.model.User;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class LoginSessionService implements SessionUseCase {
    private static final Duration REFRESH_LIFETIME = Duration.ofDays(14);
    private final LoginSessionPort loginSessionPort;
    private final LoadUserPort loadUserPort;
    private final UserRolePort userRolePort;
    private final AccessTokenPort accessTokenPort;
    private final Clock clock;

    public TokenResult open(User user) {
        var now = clock.instant();
        var sessionId = UUID.randomUUID();
        String refresh = CredentialTokens.randomToken();
        loginSessionPort.open(
                sessionId, user.id(), CredentialTokens.digest(refresh), now.plus(REFRESH_LIFETIME));
        return issue(user, sessionId, refresh, now);
    }

    @Override
    @Transactional
    public TokenResult refresh(String refreshToken) {
        if (!CredentialTokens.isRandomToken(refreshToken)) {
            throw SESSION_INVALID.failure();
        }
        String digest = CredentialTokens.digest(refreshToken);
        var session =
                loginSessionPort.findByRefreshDigest(digest).orElseThrow(SESSION_INVALID::failure);
        User user =
                loadUserPort
                        .findByIdForUpdate(session.userId())
                        .orElseThrow(SESSION_INVALID::failure);
        String nextRefreshToken = CredentialTokens.randomToken();
        var now = clock.instant();
        if (!loginSessionPort.rotate(
                session.id(),
                digest,
                CredentialTokens.digest(nextRefreshToken),
                now,
                now.plus(REFRESH_LIFETIME))) {
            throw SESSION_INVALID.failure();
        }
        return issue(user, session.id(), nextRefreshToken, now);
    }

    private TokenResult issue(User user, UUID session, String refresh, Instant now) {
        var roles = userRolePort.findRolesByUserId(user.id());
        if (roles.isEmpty()) {
            throw SESSION_INVALID.failure();
        }
        return new TokenResult(
                accessTokenPort.createAccessToken(user.id(), roles, session), refresh);
    }

    @Override
    @Transactional
    public void logout(long userId, UUID sessionId) {
        loginSessionPort.close(userId, sessionId);
    }
}
