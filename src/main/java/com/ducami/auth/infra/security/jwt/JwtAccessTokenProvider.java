package com.ducami.auth.infra.security.jwt;

import com.ducami.auth.application.port.out.AccessTokenPort;
import com.ducami.auth.domain.model.UserRoleType;
import com.ducami.auth.infra.security.config.JwtProperties;
import com.ducami.common.security.jwt.JwtPayloadParser;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class JwtAccessTokenProvider implements AccessTokenPort {

    private static final Duration ACCESS_TOKEN_LIFETIME = Duration.ofMinutes(30);

    private final JwtProperties jwtProperties;
    private final JwtEncoder jwtEncoder;

    @Override
    public String issue(long userId, Set<UserRoleType> roles, UUID sessionId, Instant now) {
        var roleNames = roles.stream().sorted().map(Enum::name).toList();
        var claims =
                JwtClaimsSet.builder()
                        .issuer(jwtProperties.issuer())
                        .audience(List.of(JwtPayloadParser.AUDIENCE))
                        .subject(Long.toString(userId))
                        .id(UUID.randomUUID().toString())
                        .issuedAt(now)
                        .expiresAt(now.plus(ACCESS_TOKEN_LIFETIME))
                        .claim(JwtPayloadParser.SESSION_ID_CLAIM, sessionId.toString())
                        .claim(JwtPayloadParser.ROLES_CLAIM, roleNames)
                        .build();

        return jwtEncoder.encode(JwtEncoderParameters.from(claims)).getTokenValue();
    }
}
