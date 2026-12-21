package com.ducami.auth.application.service;

import static com.ducami.auth.domain.exception.AuthStatusCode.SESSION_INVALID;

import com.ducami.auth.application.auth.CredentialTokens;
import com.ducami.auth.application.port.in.TokenUseCase;
import com.ducami.auth.application.port.in.result.TokenResult;
import com.ducami.auth.application.port.out.AccessTokenPort;
import com.ducami.auth.application.port.out.LoadUserPort;
import com.ducami.auth.application.port.out.RefreshTokenPort;
import com.ducami.auth.application.port.out.RefreshTokenPort.Session;
import com.ducami.auth.application.port.out.UserRolePort;
import com.ducami.auth.domain.model.UserRoleType;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class TokenService implements TokenUseCase {

    private final RefreshTokenPort refreshTokenPort;
    private final AccessTokenPort accessTokenPort;
    private final LoadUserPort loadUserPort;
    private final UserRolePort userRolePort;

    TokenResult issue(long userId) {
        var session = new Session(userId, UUID.randomUUID());
        var roles = loadRoles(userId);
        var tokens = createTokens(session, roles);
        refreshTokenPort.save(session, CredentialTokens.digest(tokens.refreshToken()), roles);
        return tokens;
    }

    @Override
    @Transactional
    public TokenResult refresh(String refreshToken) {
        if (!CredentialTokens.isRandomToken(refreshToken)) {
            throw SESSION_INVALID.failure();
        }

        String previous = CredentialTokens.digest(refreshToken);
        var session = refreshTokenPort.findByDigest(previous).orElseThrow(SESSION_INVALID::failure);

        // Serialize with password changes, account removal and other logins.
        loadUserPort.findByIdForUpdate(session.userId()).orElseThrow(SESSION_INVALID::failure);
        var roles = loadRoles(session.userId());
        var tokens = createTokens(session, roles);
        String next = CredentialTokens.digest(tokens.refreshToken());
        if (!refreshTokenPort.rotate(session, previous, next, roles)) {
            throw SESSION_INVALID.failure();
        }
        return tokens;
    }

    @Override
    public void logout(long userId, UUID sessionId) {
        refreshTokenPort.close(userId, sessionId);
    }

    private Set<UserRoleType> loadRoles(long userId) {
        var roles = userRolePort.findRolesByUserId(userId);
        if (roles.isEmpty()) {
            throw SESSION_INVALID.failure();
        }
        return roles;
    }

    private TokenResult createTokens(Session session, Set<UserRoleType> roles) {
        String accessToken =
                accessTokenPort.createAccessToken(session.userId(), roles, session.id());
        return new TokenResult(accessToken, CredentialTokens.randomToken());
    }
}
