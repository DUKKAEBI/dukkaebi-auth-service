package com.ducami.auth.application.service;

import static com.ducami.auth.domain.exception.AuthStatusCode.SESSION_INVALID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.ducami.auth.application.auth.CredentialTokens;
import com.ducami.auth.application.port.out.AccessTokenPort;
import com.ducami.auth.application.port.out.LoadUserPort;
import com.ducami.auth.application.port.out.RefreshTokenPort;
import com.ducami.auth.application.port.out.RefreshTokenPort.Session;
import com.ducami.auth.application.port.out.UserRolePort;
import com.ducami.auth.domain.model.User;
import com.ducami.auth.domain.model.UserRoleType;
import com.ducami.common.core.exception.DomainException;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TokenServiceTest {

    private final RefreshTokenPort refreshTokenPort = mock(RefreshTokenPort.class);
    private final AccessTokenPort accessTokenPort = mock(AccessTokenPort.class);
    private final LoadUserPort loadUserPort = mock(LoadUserPort.class);
    private final UserRolePort userRolePort = mock(UserRolePort.class);
    private final TokenService service =
            new TokenService(refreshTokenPort, accessTokenPort, loadUserPort, userRolePort);

    @Test
    void signingFailureLeavesPreviousRefreshTokenIntact() {
        var session = new Session(42L, UUID.randomUUID());
        var roles = Set.of(UserRoleType.MEMBER);
        var previous = CredentialTokens.randomToken();
        var digest = CredentialTokens.digest(previous);
        when(refreshTokenPort.findByDigest(digest)).thenReturn(Optional.of(session));
        when(loadUserPort.findByIdForUpdate(session.userId()))
                .thenReturn(Optional.of(mock(User.class)));
        when(userRolePort.findRolesByUserId(session.userId())).thenReturn(roles);
        when(accessTokenPort.createAccessToken(session.userId(), roles, session.id()))
                .thenThrow(new IllegalStateException("Signing failed"));

        assertThatThrownBy(() -> service.refresh(previous))
                .isInstanceOf(IllegalStateException.class);

        verify(refreshTokenPort).findByDigest(digest);
        verifyNoMoreInteractions(refreshTokenPort);
    }

    @Test
    void noLoginIsCreatedForAnAccountWithoutRoles() {
        when(userRolePort.findRolesByUserId(42L)).thenReturn(Set.of());
        assertThatThrownBy(() -> service.issue(42L))
                .isInstanceOfSatisfying(
                        DomainException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(SESSION_INVALID));
        verifyNoInteractions(accessTokenPort, refreshTokenPort);
    }

    @Test
    void malformedRefreshTokenIsRejectedBeforeLookingUpALogin() {
        assertThatThrownBy(() -> service.refresh("not-a-refresh-token"))
                .isInstanceOfSatisfying(
                        DomainException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(SESSION_INVALID));
        verifyNoInteractions(refreshTokenPort, loadUserPort, userRolePort, accessTokenPort);
    }
}
