package com.ducami.auth.infra.security.jwt;

import com.ducami.auth.application.port.out.RefreshTokenPort;
import com.ducami.auth.application.port.out.UserRolePort;
import com.ducami.common.core.exception.DomainException;
import com.ducami.common.security.authentication.SessionUnavailableException;
import com.ducami.common.security.jwt.JwtPayloadParser;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/** Auth's decoder is shared by HTTP and gRPC. */
@Component
@RequiredArgsConstructor
public class JwtSessionValidator implements OAuth2TokenValidator<Jwt> {

    private final RefreshTokenPort refreshTokenPort;
    private final UserRolePort userRolePort;

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {
        var principal = JwtPayloadParser.parse(jwt);
        try {
            if (!refreshTokenPort.isActive(
                    principal.userId(), principal.sessionId(), principal.roles())) {
                return invalid();
            }
            var currentRoles =
                    userRolePort.findRolesByUserId(principal.userId()).stream()
                            .map(Enum::name)
                            .collect(Collectors.toSet());
            return currentRoles.equals(principal.roles())
                    ? OAuth2TokenValidatorResult.success()
                    : invalid();
        } catch (DomainException | DataAccessException unavailable) {
            throw new SessionUnavailableException(unavailable);
        }
    }

    private OAuth2TokenValidatorResult invalid() {
        return OAuth2TokenValidatorResult.failure(new OAuth2Error(OAuth2ErrorCodes.INVALID_TOKEN));
    }
}
