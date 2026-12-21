package com.ducami.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ducami.auth.application.auth.CredentialTokens;
import com.ducami.auth.application.port.in.AuthRecoveryUseCase;
import com.ducami.auth.application.port.in.EmailVerificationUseCase;
import com.ducami.auth.application.port.in.LoginUseCase;
import com.ducami.auth.application.port.in.SignUpUseCase;
import com.ducami.auth.application.port.in.TokenUseCase;
import com.ducami.auth.application.port.in.UserUseCase;
import com.ducami.auth.application.port.in.command.LoginCommand;
import com.ducami.auth.application.port.in.command.SignUpCommand;
import com.ducami.auth.application.port.in.result.TokenResult;
import com.ducami.auth.application.port.out.AuthMailPort;
import com.ducami.auth.domain.model.UserRoleType;
import com.ducami.common.core.exception.DomainException;
import com.ducami.common.security.jwt.JwtSession;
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
import org.springframework.data.redis.core.StringRedisTemplate;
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
@EnabledIfEnvironmentVariable(named = "AUTH_TEST_REDIS_PORT", matches = ".+")
class AuthFlowTest {
    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry props) throws Exception {
        props.add("spring.datasource.url", () -> System.getenv("AUTH_TEST_DB_URL"));
        props.add("spring.datasource.username", () -> System.getenv("AUTH_TEST_DB_USER"));
        props.add("spring.datasource.password", () -> System.getenv("AUTH_TEST_DB_PASSWORD"));
        props.add("spring.data.redis.host", () -> "127.0.0.1");
        props.add("spring.data.redis.port", () -> System.getenv("AUTH_TEST_REDIS_PORT"));
        props.add(
                "spring.data.redis.username",
                () -> System.getenv().getOrDefault("AUTH_TEST_REDIS_USERNAME", "default"));
        props.add(
                "spring.data.redis.password",
                () -> System.getenv().getOrDefault("AUTH_TEST_REDIS_PASSWORD", ""));
        var rsa = KeyPairGenerator.getInstance("RSA");
        rsa.initialize(2048);
        var key =
                Base64.getEncoder().encodeToString(rsa.generateKeyPair().getPrivate().getEncoded());
        props.add("jwt.private-key", () -> key);
    }

    @Autowired SignUpUseCase signUp;
    @Autowired LoginUseCase loginUseCase;
    @Autowired TokenUseCase tokenUseCase;
    @Autowired AuthRecoveryUseCase recovery;
    @Autowired EmailVerificationUseCase emails;
    @Autowired UserUseCase userUseCase;
    @Autowired JdbcClient db;
    @Autowired StringRedisTemplate redis;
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
            tokenUseCase.logout(
                    userId, UUID.fromString(decoder.decode(token).getClaimAsString("sid")));
            assertThatThrownBy(() -> authenticated.getUser(ownUser))
                    .isInstanceOfSatisfying(
                            StatusRuntimeException.class,
                            ex ->
                                    assertThat(ex.getStatus().getCode())
                                            .isEqualTo(Status.Code.UNAUTHENTICATED));
        } finally {
            channel.shutdownNow();
        }
    }

    @Test
    void http_publicEndpointsAreMethodSpecificAndDefaultToAuthenticated() throws Exception {
        mvc.perform(get("/.well-known/jwks.json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keys[0].kty").value("RSA"));
        mvc.perform(get("/actuator/health/liveness")).andExpect(status().isOk());

        for (String path :
                List.of(
                        "/api/v1/auth/sign-in",
                        "/api/v1/auth/refresh",
                        "/api/v1/users/me",
                        "/api/v1/auth/unknown")) {
            mvc.perform(get(path))
                    .andExpect(status().isUnauthorized())
                    .andExpect(result -> assertThat(result.getRequest().getSession(false)).isNull())
                    .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
        }
        for (String path :
                List.of("/.well-known/jwks.json", "/api/v1/auth/logout", "/actuator/info")) {
            mvc.perform(post(path)).andExpect(status().isUnauthorized());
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
                .andExpect(status().isNotFound());

        var refreshRequest = Map.of("token", tokens.refreshToken());
        var refreshed =
                mvc.perform(postAuthJson("refresh", refreshRequest))
                        .andExpect(status().isOk())
                        .andReturn();
        var nextTokens = readTokens(refreshed);
        assertThat(nextTokens.refreshToken()).isNotBlank().isNotEqualTo(tokens.refreshToken());
        var oldJwt = decoder.decode(tokens.accessToken());
        var newJwt = decoder.decode(nextTokens.accessToken());
        assertThat(newJwt.getClaimAsString("sid")).isEqualTo(oldJwt.getClaimAsString("sid"));
        assertThat(newJwt.getId()).isNotEqualTo(oldJwt.getId());

        String nextBearer = "Bearer " + nextTokens.accessToken();
        mvc.perform(post("/api/v1/auth/logout").header(HttpHeaders.AUTHORIZATION, nextBearer))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, nextBearer))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
        mvc.perform(postAuthJson("refresh", Map.of("token", nextTokens.refreshToken())))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("SESSION_INVALID"));
    }

    @Test
    void replayRevokesOnlyTheAffectedLoginEvenAfterMultipleRotations() throws Exception {
        register();
        var pc = loginWith(password);
        var phone = loginWith(password);
        var rotated = tokenUseCase.refresh(pc.refreshToken());
        var latest = tokenUseCase.refresh(rotated.refreshToken());

        mvc.perform(postAuthJson("refresh", Map.of("token", pc.refreshToken())))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("SESSION_INVALID"));
        for (var revoked : List.of(pc, rotated, latest)) {
            assertThatThrownBy(() -> decoder.decode(revoked.accessToken()))
                    .isInstanceOf(JwtValidationException.class);
            assertThatThrownBy(() -> tokenUseCase.refresh(revoked.refreshToken()))
                    .isInstanceOf(DomainException.class);
        }
        assertThat(decoder.decode(phone.accessToken()).getSubject()).isNotBlank();
        assertThat(tokenUseCase.refresh(phone.refreshToken()).accessToken()).isNotBlank();
    }

    @Test
    void expiredAccessCanBeRefreshedUntilTheLoginIsRevoked() {
        register();
        var tokens = loginWith(password);
        var jwt = decoder.decode(tokens.accessToken());
        assertThat(jwt.getExpiresAt()).isEqualTo(now.plusSeconds(1800));
        when(clock.instant()).thenReturn(now.plusSeconds(1800));
        assertThatThrownBy(() -> decoder.decode(tokens.accessToken()))
                .isInstanceOf(JwtValidationException.class);
        var refreshed = tokenUseCase.refresh(tokens.refreshToken());
        assertThat(decoder.decode(refreshed.accessToken()).getClaimAsString("sid"))
                .isEqualTo(jwt.getClaimAsString("sid"));
    }

    @Test
    void redisStoresOnlyDigestsAndExpiresEachLoginIndependently() {
        register();
        var first = loginWith(password);
        var second = loginWith(password);
        var jwt = decoder.decode(first.accessToken());
        var sid = jwt.getClaimAsString("sid");
        var digest = CredentialTokens.digest(first.refreshToken());
        var uid = Long.parseLong(jwt.getSubject());
        String key = "auth:refresh:{" + uid + "}";
        String lookup = "auth:rt:" + digest;
        var fields = redis.<String, String>opsForHash();
        assertThat(fields.get(key, sid)).isEqualTo(digest);
        assertThat(fields.get(JwtSession.key(uid), sid)).isEqualTo("MEMBER");
        assertThat(redis.opsForValue().get(lookup)).isEqualTo(uid + ":" + sid);
        for (var hash : List.of(key, JwtSession.key(uid))) {
            assertThat(fields.getTimeToLive(hash, List.of(sid)).ttlOf(sid))
                    .isBetween(Duration.ofDays(14).minusSeconds(10), Duration.ofDays(14));
        }
        assertThat(redis.getExpire(lookup))
                .isBetween(
                        Duration.ofDays(14).minusSeconds(10).toSeconds(),
                        Duration.ofDays(14).toSeconds());
        assertThatThrownBy(() -> tokenUseCase.refresh(CredentialTokens.randomToken()))
                .isInstanceOf(DomainException.class);
        assertThat(decoder.decode(first.accessToken()).getSubject()).isEqualTo(jwt.getSubject());

        fields.expire(key, Duration.ZERO, List.of(sid));
        fields.expire(JwtSession.key(uid), Duration.ZERO, List.of(sid));
        assertThatThrownBy(() -> decoder.decode(first.accessToken()))
                .isInstanceOf(JwtValidationException.class);
        assertThatThrownBy(() -> tokenUseCase.refresh(first.refreshToken()))
                .isInstanceOf(DomainException.class);
        assertThat(tokenUseCase.refresh(second.refreshToken()).accessToken()).isNotBlank();
        assertThat(first.toString()).doesNotContain(first.accessToken(), first.refreshToken());
    }

    @Test
    void rotationRenewsOnlyTheNewTokenAndItsLogin() {
        register();
        var tokens = loginWith(password);
        var jwt = decoder.decode(tokens.accessToken());
        long userId = Long.parseLong(jwt.getSubject());
        String sid = jwt.getClaimAsString("sid");
        String previous = "auth:rt:" + CredentialTokens.digest(tokens.refreshToken());
        var hashes = List.of("auth:refresh:{" + userId + "}", JwtSession.key(userId));
        var fields = redis.<String, String>opsForHash();

        // The preceding digest must not live longer just because its successor was issued.
        redis.expire(previous, Duration.ofMinutes(1));
        for (String hash : hashes) {
            fields.expire(hash, Duration.ofMinutes(1), List.of(sid));
        }

        var next = tokenUseCase.refresh(tokens.refreshToken());
        assertThat(redis.getExpire(previous)).isBetween(1L, 60L);
        String current = "auth:rt:" + CredentialTokens.digest(next.refreshToken());
        assertThat(redis.getExpire(current))
                .isBetween(
                        Duration.ofDays(14).minusSeconds(10).toSeconds(),
                        Duration.ofDays(14).toSeconds());
        for (String hash : hashes) {
            assertThat(fields.getTimeToLive(hash, List.of(sid)).ttlOf(sid))
                    .isBetween(Duration.ofDays(14).minusSeconds(10), Duration.ofDays(14));
        }

        redis.delete(previous);
        assertThatThrownBy(() -> tokenUseCase.refresh(tokens.refreshToken()))
                .isInstanceOf(DomainException.class);
        assertThat(decoder.decode(next.accessToken()).getSubject()).isEqualTo(jwt.getSubject());
        assertThat(tokenUseCase.refresh(next.refreshToken()).accessToken()).isNotBlank();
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
        assertThatThrownBy(() -> tokenUseCase.refresh(tokens.accessToken()))
                .isInstanceOf(DomainException.class);
        assertThat(tokenUseCase.refresh(tokens.refreshToken()).refreshToken())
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
                            return Optional.of(tokenUseCase.refresh(tokens.refreshToken()));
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
            // The second request replays the consumed token and closes this login.
            assertThatThrownBy(() -> decoder.decode(winner.accessToken()))
                    .isInstanceOf(JwtValidationException.class);
            assertThatThrownBy(() -> tokenUseCase.refresh(winner.refreshToken()))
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
        var recent = loginWith(password);
        recovery.reset(reset.get(), "changed-password");
        assertThatThrownBy(() -> decoder.decode(recent.accessToken()))
                .isInstanceOf(JwtValidationException.class);
        assertThatThrownBy(() -> recovery.reset(reset.get(), "changed-again"))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> tokenUseCase.refresh(first.refreshToken()))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> tokenUseCase.refresh(other.refreshToken()))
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
        var secondDevice = loginWith(password);
        var otherJwt = decoder.decode(secondDevice.accessToken());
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
        var both = tokenUseCase.refresh(initial.refreshToken());
        await().atMost(Duration.ofSeconds(8))
                .untilAsserted(() ->
                        assertThat(
                                        redis.opsForHash()
                                                .get(
                                                        JwtSession.key(userId),
                                                        otherJwt.getClaimAsString("sid")))
                                .isNull());
        assertThat(
                        redis.opsForHash()
                                .get(JwtSession.key(userId), initialJwt.getClaimAsString("sid")))
                .isEqualTo("ADMIN,MEMBER");
        assertThat(decoder.decode(both.accessToken()).getClaimAsStringList("roles"))
                .containsExactlyInAnyOrder("MEMBER", "ADMIN");
        assertThat(userUseCase.getUser(userId).roles())
                .containsExactlyInAnyOrder(UserRoleType.MEMBER, UserRoleType.ADMIN);
        db.sql("delete from user_roles where user_id=? and role='ADMIN'").param(userId).update();
        await().atMost(Duration.ofSeconds(8))
                .untilAsserted(() -> assertThat(redis.hasKey(JwtSession.key(userId))).isFalse());
        assertThatThrownBy(() -> decoder.decode(both.accessToken()))
                .isInstanceOf(JwtValidationException.class);
        assertThat(
                        decoder.decode(tokenUseCase.refresh(both.refreshToken()).accessToken())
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
        assertThatThrownBy(() -> tokenUseCase.refresh(other.refreshToken()))
                .isInstanceOf(DomainException.class);
        assertThat(decoder.decode(tokens.accessToken()).getSubject()).isEqualTo(Long.toString(id));
        userUseCase.withdraw(id, "new-password");
        assertThatThrownBy(() -> decoder.decode(tokens.accessToken()))
                .isInstanceOf(JwtValidationException.class);
        assertThatThrownBy(() -> tokenUseCase.refresh(tokens.refreshToken()))
                .isInstanceOf(DomainException.class);
    }
}
