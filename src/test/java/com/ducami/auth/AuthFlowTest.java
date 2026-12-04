package com.ducami.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ducami.auth.application.port.in.AuthRecoveryUseCase;
import com.ducami.auth.application.port.in.EmailVerificationUseCase;
import com.ducami.auth.application.port.in.LoginUseCase;
import com.ducami.auth.application.port.in.SessionUseCase;
import com.ducami.auth.application.port.in.SignUpUseCase;
import com.ducami.auth.application.port.in.UserUseCase;
import com.ducami.auth.application.port.in.command.LoginCommand;
import com.ducami.auth.application.port.in.command.SignUpCommand;
import com.ducami.auth.application.port.in.result.TokenResult;
import com.ducami.auth.application.port.out.AuthMailPort;
import com.ducami.auth.domain.model.UserRoleType;
import com.ducami.common.core.exception.DomainException;
import com.ducami.contracts.user.v1.GetUserRequest;
import com.ducami.contracts.user.v1.UserServiceGrpc;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import io.grpc.Grpc;
import io.grpc.InsecureChannelCredentials;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import java.security.KeyPairGenerator;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.grpc.client.interceptor.security.BearerTokenAuthenticationInterceptor;
import org.springframework.grpc.server.lifecycle.GrpcServerLifecycle;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidationException;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(properties = "spring.grpc.server.port=0")
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "AUTH_TEST_DB_URL", matches = ".+")
class AuthFlowTest {
    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry props) throws Exception {
        props.add("spring.datasource.url", () -> System.getenv("AUTH_TEST_DB_URL"));
        props.add("spring.datasource.username", () -> System.getenv("AUTH_TEST_DB_USER"));
        props.add("spring.datasource.password", () -> System.getenv("AUTH_TEST_DB_PASSWORD"));
        var rsa = KeyPairGenerator.getInstance("RSA");
        rsa.initialize(2048);
        var key =
                Base64.getEncoder().encodeToString(rsa.generateKeyPair().getPrivate().getEncoded());
        props.add("jwt.private-key", () -> key);
    }

    @Autowired SignUpUseCase signUp;
    @Autowired LoginUseCase loginUseCase;
    @Autowired SessionUseCase sessions;
    @Autowired AuthRecoveryUseCase recovery;
    @Autowired EmailVerificationUseCase emails;
    @Autowired UserUseCase userUseCase;
    @Autowired JdbcClient db;
    @Autowired JwtDecoder decoder;
    @Autowired GrpcServerLifecycle grpcServer;
    @Autowired RSAKey signingKey;
    @Autowired MockMvc mvc;
    @Autowired JsonMapper jsonMapper;
    @MockitoBean AuthMailPort mail;
    @MockitoBean Clock clock;
    Instant now;
    String login, email, nickname;
    final String password = "first-password";
    final AtomicReference<String> code = new AtomicReference<>(), reset = new AtomicReference<>();

    @BeforeEach
    void setup() {
        now = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        when(clock.instant()).thenReturn(now);
        var suffix = UUID.randomUUID().toString().substring(0, 8);
        login = "id" + suffix;
        nickname = "닉" + suffix;
        email = login + "@example.test";
        doAnswer(
                        call -> {
                            code.set(call.getArgument(1));
                            return null;
                        })
                .when(mail)
                .verification(anyString(), anyString());
        doAnswer(
                        call -> {
                            reset.set(call.getArgument(1));
                            return null;
                        })
                .when(mail)
                .reset(anyString(), anyString());
    }

    String proof() {
        emails.sendCode(email);
        return emails.verifyCode(email, code.get());
    }

    TokenResult loginWith(String value) {
        return loginUseCase.login(new LoginCommand(login, value));
    }

    void register() {
        signUp.signUp(new SignUpCommand(login, password, nickname, email, proof(), true, true));
    }

    @Test
    void grpcUserLookup_requiresAuthenticationAndChecksOwnership() {
        register();
        String token = loginWith(password).accessToken();
        long userId = Long.parseLong(decoder.decode(token).getSubject());
        var ownUser = GetUserRequest.newBuilder().setUserId(userId).build();
        var otherUser = GetUserRequest.newBuilder().setUserId(userId + 1).build();
        var channel =
                Grpc.newChannelBuilderForAddress(
                                "127.0.0.1",
                                grpcServer.getPort(),
                                InsecureChannelCredentials.create())
                        .build();

        try {
            var stub =
                    UserServiceGrpc.newBlockingStub(channel).withDeadlineAfter(5, TimeUnit.SECONDS);
            assertThatThrownBy(() -> stub.getUser(ownUser))
                    .isInstanceOfSatisfying(
                            StatusRuntimeException.class,
                            ex ->
                                    assertThat(ex.getStatus().getCode())
                                            .isEqualTo(Status.Code.UNAUTHENTICATED));

            var authenticated =
                    stub.withInterceptors(new BearerTokenAuthenticationInterceptor(token));
            assertThatThrownBy(() -> authenticated.getUser(GetUserRequest.getDefaultInstance()))
                    .isInstanceOfSatisfying(
                            StatusRuntimeException.class,
                            ex ->
                                    assertThat(ex.getStatus().getCode())
                                            .isEqualTo(Status.Code.INVALID_ARGUMENT));
            var response = authenticated.getUser(ownUser);
            assertThat(response.getUserId()).isEqualTo(userId);
            assertThat(response.getNickname()).isEqualTo(nickname);
            assertThatThrownBy(() -> authenticated.getUser(otherUser))
                    .isInstanceOfSatisfying(
                            StatusRuntimeException.class,
                            ex ->
                                    assertThat(ex.getStatus().getCode())
                                            .isEqualTo(Status.Code.PERMISSION_DENIED));
        } finally {
            channel.shutdownNow();
        }
    }

    @Test
    void http_signupThroughLogout_enforcesSession() throws Exception {
        var signup = new SignUpCommand(login, password, nickname, email, proof(), true, true);
        mvc.perform(postAuthJson("sign-up", signup))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true));

        var signedIn =
                mvc.perform(postAuthJson("sign-in", new LoginCommand(login, password)))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.success").value(true))
                        .andReturn();
        var tokens = readTokens(signedIn);
        String bearer = "Bearer " + tokens.accessToken();
        mvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.loginId").value(login));
        mvc.perform(get("/internal/session").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isNoContent());

        var refreshRequest = Map.of("token", tokens.refreshToken());
        var refreshed =
                mvc.perform(postAuthJson("refresh", refreshRequest))
                        .andExpect(status().isOk())
                        .andReturn();
        var nextTokens = readTokens(refreshed);
        assertThat(nextTokens.refreshToken()).isNotBlank().isNotEqualTo(tokens.refreshToken());
        mvc.perform(postAuthJson("refresh", refreshRequest))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("SESSION_INVALID"));

        String nextBearer = "Bearer " + nextTokens.accessToken();
        mvc.perform(post("/api/v1/auth/logout").header(HttpHeaders.AUTHORIZATION, nextBearer))
                .andExpect(status().isOk());
        mvc.perform(get("/internal/session").header(HttpHeaders.AUTHORIZATION, nextBearer))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
        mvc.perform(postAuthJson("refresh", Map.of("token", nextTokens.refreshToken())))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("SESSION_INVALID"));
    }

    private MockHttpServletRequestBuilder postAuthJson(String endpoint, Object body) {
        return post("/api/v1/auth/" + endpoint)
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsBytes(body));
    }

    private TokenResult readTokens(MvcResult response) {
        var body = jsonMapper.readTree(response.getResponse().getContentAsByteArray());
        return jsonMapper.treeToValue(body.required("data"), TokenResult.class);
    }

    @Test
    void signup_requiresLatestUnexpiredCodeAndOneTimeProof() {
        emails.sendCode(email);
        String old = code.get();
        emails.sendCode(email);
        assertThatThrownBy(() -> emails.verifyCode(email, old)).isInstanceOf(DomainException.class);
        when(clock.instant()).thenReturn(now.plusSeconds(600));
        assertThatThrownBy(() -> emails.verifyCode(email, code.get()))
                .isInstanceOf(DomainException.class);
        var command = new SignUpCommand(login, password, nickname, email, proof(), true, true);
        signUp.signUp(command);
        assertThatThrownBy(() -> signUp.signUp(command)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> emails.sendCode(email)).isInstanceOf(DomainException.class);
    }

    @Test
    public void accessAndRefreshTokens_haveSeparateUses() {
        register();
        var tokens = loginWith(password);

        assertThatThrownBy(() -> decoder.decode(tokens.refreshToken()))
                .isInstanceOf(JwtException.class);
        assertThatThrownBy(() -> sessions.refresh(tokens.accessToken()))
                .isInstanceOf(DomainException.class);
        assertThat(sessions.refresh(tokens.refreshToken()).refreshToken())
                .isNotEqualTo(tokens.refreshToken());
    }

    @Test
    void refresh_concurrentCalls_onlyOneCommits() throws Exception {
        register();
        var tokens = loginWith(password);
        var gate = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            Callable<Optional<TokenResult>> work =
                    () -> {
                        gate.await();
                        try {
                            return Optional.of(sessions.refresh(tokens.refreshToken()));
                        } catch (DomainException ex) {
                            assertThat(ex.getStatusCode().getStatus()).isEqualTo(401);
                            return Optional.empty();
                        }
                    };
            var a = pool.submit(work);
            var b = pool.submit(work);
            gate.countDown();
            var winners =
                    java.util.stream.Stream.of(
                                    a.get(10, TimeUnit.SECONDS), b.get(10, TimeUnit.SECONDS))
                            .flatMap(Optional::stream)
                            .toList();
            assertThat(winners).hasSize(1);
            var winner = winners.getFirst();
            assertThat(winner.accessToken()).isNotEqualTo(tokens.accessToken());
            assertThat(decoder.decode(winner.accessToken()).getExpiresAt())
                    .isEqualTo(now.plusSeconds(1800));
            when(clock.instant()).thenReturn(now.plus(Duration.ofDays(14)));
            assertThatThrownBy(() -> sessions.refresh(winner.refreshToken()))
                    .isInstanceOf(DomainException.class);
        }
    }

    @Test
    void reset_replacementExpiryAndSessionRevocation() {
        register();
        var first = loginWith(password);
        var other = loginWith(password);
        recovery.requestReset(login, email);
        String stale = reset.get();
        recovery.requestReset(login, email);
        assertThatThrownBy(() -> recovery.reset(stale, "changed-password"))
                .isInstanceOf(DomainException.class);
        when(clock.instant()).thenReturn(now.plusSeconds(1800));
        assertThatThrownBy(() -> recovery.reset(reset.get(), "changed-password"))
                .isInstanceOf(DomainException.class);
        recovery.requestReset(login, email);
        recovery.reset(reset.get(), "changed-password");
        assertThatThrownBy(() -> recovery.reset(reset.get(), "changed-again"))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> sessions.refresh(first.refreshToken()))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> sessions.refresh(other.refreshToken()))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> loginWith(password)).isInstanceOf(DomainException.class);
        assertThat(loginWith("changed-password").accessToken()).isNotBlank();
    }

    @Test
    void accessToken_requiresNumericSubjectAndNonEmptyRolesArray() {
        register();
        var token = decoder.decode(loginWith(password).accessToken());
        assertThat(token.getClaims()).doesNotContainKey("role");
        var claims =
                JwtClaimsSet.builder().claims(values -> values.putAll(token.getClaims())).build();
        var roleOnly =
                JwtClaimsSet.from(claims)
                        .claims(values -> values.remove("roles"))
                        .claim("role", "MEMBER")
                        .build();
        var uuidSubject = JwtClaimsSet.from(claims).subject(UUID.randomUUID().toString()).build();
        var emptyRoles = JwtClaimsSet.from(claims).claim("roles", List.of()).build();
        var encoder = new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(signingKey)));
        for (var invalid : List.of(roleOnly, uuidSubject, emptyRoles)) {
            var signed = encoder.encode(JwtEncoderParameters.from(invalid)).getTokenValue();
            assertThatThrownBy(() -> decoder.decode(signed))
                    .isInstanceOf(JwtValidationException.class);
        }
    }

    @Test
    void duplicateSignup_rollsBackWithoutConsumingEmailProof() {
        register();
        email = "other-" + email;
        var anotherProof = proof();
        var duplicate =
                new SignUpCommand(login, password, nickname, email, anotherProof, true, true);
        assertThatThrownBy(() -> signUp.signUp(duplicate))
                .isInstanceOfSatisfying(
                        DomainException.class,
                        ex -> assertThat(ex.getStatusCode().getStatus()).isEqualTo(409));
        signUp.signUp(
                new SignUpCommand(
                        "n" + login, password, "n" + nickname, email, anotherProof, true, true));
    }

    @Test
    void roles_change_invalidatesOldAccessAndRefreshLoadsAllCurrentRoles() {
        register();
        var initial = loginWith(password);
        var initialJwt = decoder.decode(initial.accessToken());
        long userId = Long.parseLong(initialJwt.getSubject());
        assertThat(initialJwt.getClaimAsStringList("roles")).containsExactly("MEMBER");
        var user = userUseCase.getUser(userId);
        assertThat(user.id()).isEqualTo(userId);
        assertThat(user.createdAt()).isEqualTo(now);
        assertThat(user.updatedAt()).isEqualTo(now);
        db.sql("insert into user_roles(user_id, role) values (?, 'ADMIN')").param(userId).update();
        assertThatThrownBy(() -> decoder.decode(initial.accessToken()))
                .isInstanceOf(JwtValidationException.class);
        var both = sessions.refresh(initial.refreshToken());
        assertThat(decoder.decode(both.accessToken()).getClaimAsStringList("roles"))
                .containsExactlyInAnyOrder("MEMBER", "ADMIN");
        assertThat(userUseCase.getUser(userId).roles())
                .containsExactlyInAnyOrder(UserRoleType.MEMBER, UserRoleType.ADMIN);
        db.sql("delete from user_roles where user_id=? and role='ADMIN'").param(userId).update();
        assertThatThrownBy(() -> decoder.decode(both.accessToken()))
                .isInstanceOf(JwtValidationException.class);
        assertThat(
                        decoder.decode(sessions.refresh(both.refreshToken()).accessToken())
                                .getClaimAsStringList("roles"))
                .containsExactly("MEMBER");
    }

    @Test
    void user_editAndWithdraw_updatesTimestampsAndDeletesSessionsAndRoles() {
        register();
        var tokens = loginWith(password);
        var jwt = decoder.decode(tokens.accessToken());
        long id = Long.parseLong(jwt.getSubject());
        var sid = UUID.fromString(jwt.getClaimAsString("sid"));
        var other = loginWith(password);
        when(clock.instant()).thenReturn(now.plusSeconds(5));
        userUseCase.changeNickname(id, "새" + nickname);
        var user = userUseCase.getUser(id);
        assertThat(user.updatedAt()).isEqualTo(now.plusSeconds(5));
        assertThat(user.createdAt()).isEqualTo(now);
        String newEmail = "new-" + email;
        emails.sendCode(newEmail);
        userUseCase.changeEmail(id, newEmail, emails.verifyCode(newEmail, code.get()));
        assertThat(userUseCase.getUser(id).email()).isEqualTo(newEmail);
        userUseCase.changePassword(id, sid, password, "new-password");
        assertThatThrownBy(() -> decoder.decode(other.accessToken()))
                .isInstanceOf(JwtValidationException.class);
        assertThat(decoder.decode(tokens.accessToken()).getSubject()).isEqualTo(Long.toString(id));
        userUseCase.withdraw(id, "new-password");
        assertThatThrownBy(() -> decoder.decode(tokens.accessToken()))
                .isInstanceOf(JwtValidationException.class);
        assertThatThrownBy(() -> sessions.refresh(tokens.refreshToken()))
                .isInstanceOf(DomainException.class);
    }
}
