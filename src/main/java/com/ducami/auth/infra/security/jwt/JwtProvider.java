package com.ducami.auth.infra.security.jwt;

import com.ducami.auth.application.port.out.AccessTokenPort;
import com.ducami.auth.domain.model.UserRoleType;
import com.ducami.auth.infra.security.config.JwtProperties;
import com.ducami.common.security.jwt.JwtConstants;
import java.time.Clock;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class JwtProvider implements AccessTokenPort {

    private static final JwsHeader HEADER = JwsHeader.with(SignatureAlgorithm.RS256).build();

    private final JwtProperties jwtProperties;
    private final JwtEncoder jwtEncoder;
    private final Clock clock;

    @Override
    public String createAccessToken(long userId, Set<UserRoleType> roles, UUID sessionId) {
        var roleNames = roles.stream().sorted().map(Enum::name).toList();
        var issuedAt = clock.instant();
        var expiresAt = issuedAt.plus(jwtProperties.accessTokenExpiration());

        var claims =
                JwtClaimsSet.builder()
                        .issuer(jwtProperties.issuer())
                        .audience(List.of(JwtConstants.AUDIENCE))
                        .subject(Long.toString(userId))
                        .id(UUID.randomUUID().toString())
                        .issuedAt(issuedAt)
                        .expiresAt(expiresAt)
                        .claim(JwtConstants.SESSION_ID, sessionId.toString())
                        .claim(JwtConstants.ROLES, roleNames)
                        .build();

        return jwtEncoder.encode(JwtEncoderParameters.from(HEADER, claims)).getTokenValue();
    }
}
