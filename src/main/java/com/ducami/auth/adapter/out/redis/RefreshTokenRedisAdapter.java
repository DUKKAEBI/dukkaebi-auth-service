package com.ducami.auth.adapter.out.redis;

import static com.ducami.common.core.exception.CommonStatusCode.SERVICE_UNAVAILABLE;

import com.ducami.auth.application.port.out.RefreshTokenPort;
import com.ducami.auth.domain.model.UserRoleType;
import com.ducami.common.core.exception.DomainException;
import com.ducami.common.security.jwt.JwtSession;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class RefreshTokenRedisAdapter implements RefreshTokenPort {

    private static final RedisScript<Long> SAVE =
            RedisScript.of(new ClassPathResource("redis/save-refresh-token.lua"), Long.class);
    private static final RedisScript<Long> REVOKE =
            RedisScript.of(new ClassPathResource("redis/revoke-refresh-token.lua"), Long.class);

    private final StringRedisTemplate redis;
    private final RefreshTokenProperties properties;

    @Override
    public void save(Session session, String digest, Set<UserRoleType> roles) {
        long userId = session.userId();
        var keys = List.of(refreshKey(userId), JwtSession.key(userId), lookupKey(digest));
        var saved =
                execute(() ->
                        redis.execute(
                                SAVE,
                                keys,
                                session.id().toString(),
                                owner(session),
                                digest,
                                roleNames(roles),
                                lifetime()));
        if (!Long.valueOf(1).equals(saved)) {
            throw SERVICE_UNAVAILABLE.failure();
        }
    }

    @Override
    public Optional<Session> findByDigest(String digest) {
        String value = execute(() -> redis.opsForValue().get(lookupKey(digest)));
        if (value == null) {
            return Optional.empty();
        }
        int separator = value.indexOf(':');
        if (separator <= 0) {
            throw SERVICE_UNAVAILABLE.failure();
        }
        try {
            return Optional.of(
                    new Session(
                            Long.parseLong(value.substring(0, separator)),
                            UUID.fromString(value.substring(separator + 1))));
        } catch (IllegalArgumentException invalid) {
            throw SERVICE_UNAVAILABLE.failure();
        }
    }

    @Override
    public boolean rotate(
            Session session, String previousDigest, String nextDigest, Set<UserRoleType> roles) {
        long userId = session.userId();
        var keys =
                List.of(
                        refreshKey(userId),
                        JwtSession.key(userId),
                        lookupKey(nextDigest),
                        lookupKey(previousDigest));
        var rotated =
                execute(() ->
                        redis.execute(
                                SAVE,
                                keys,
                                session.id().toString(),
                                owner(session),
                                nextDigest,
                                roleNames(roles),
                                lifetime(),
                                previousDigest));
        return Long.valueOf(1).equals(rotated);
    }

    @Override
    public boolean isActive(long userId, UUID sessionId, Set<String> roles) {
        var current =
                execute(() -> redis.opsForHash().get(JwtSession.key(userId), sessionId.toString()));
        return JwtSession.roles(roles).equals(current);
    }

    @Override
    public void invalidateStaleRoles(long userId, Set<UserRoleType> roles) {
        revoke(userId, "stale", roleNames(roles));
    }

    @Override
    public void close(long userId, UUID sessionId) {
        revoke(userId, "one", sessionId.toString());
    }

    @Override
    public void closeAll(long userId) {
        revoke(userId, "all", "");
    }

    @Override
    public void closeOthers(long userId, UUID keepSessionId) {
        revoke(userId, "others", keepSessionId.toString());
    }

    private void revoke(long userId, String action, String argument) {
        var keys = List.of(refreshKey(userId), JwtSession.key(userId));
        execute(() -> redis.execute(REVOKE, keys, action, argument));
    }

    private static String owner(Session session) {
        return session.userId() + ":" + session.id();
    }

    private static String refreshKey(long userId) {
        return "auth:refresh:{" + userId + "}";
    }

    private static String lookupKey(String digest) {
        return "auth:rt:" + digest;
    }

    private String lifetime() {
        return Long.toString(properties.expiration().toSeconds());
    }

    private static String roleNames(Set<UserRoleType> roles) {
        return JwtSession.roles(roles.stream().map(Enum::name).toList());
    }

    private static <T> T execute(Supplier<T> operation) {
        try {
            return operation.get();
        } catch (DataAccessException error) {
            throw DomainException.of(SERVICE_UNAVAILABLE, error);
        }
    }
}
