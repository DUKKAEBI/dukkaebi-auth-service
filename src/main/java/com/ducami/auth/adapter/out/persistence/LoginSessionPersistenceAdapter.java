package com.ducami.auth.adapter.out.persistence;

import com.ducami.auth.adapter.out.persistence.entity.LoginSessionEntity;
import com.ducami.auth.adapter.out.persistence.repository.LoginSessionRepository;
import com.ducami.auth.application.port.out.LoginSessionPort;
import com.ducami.auth.domain.model.UserRoleType;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class LoginSessionPersistenceAdapter implements LoginSessionPort {
    private final LoginSessionRepository loginSessionRepository;

    @Override
    public void open(UUID id, long userId, String digest, Instant until) {
        loginSessionRepository.save(new LoginSessionEntity(id, userId, digest, until));
    }

    @Override
    public Optional<Session> findByRefreshDigest(String digest) {
        return loginSessionRepository
                .findByRefreshDigest(digest)
                .map(s -> new Session(s.getId(), s.getUserId()));
    }

    @Override
    public boolean rotate(UUID id, String previous, String next, Instant now, Instant until) {
        return loginSessionRepository.rotate(id, previous, next, now, until) == 1;
    }

    @Override
    public Set<UserRoleType> activeRoles(long userId, UUID session, Instant now) {
        return loginSessionRepository.activeRoles(userId, session, now);
    }

    @Override
    public void close(long userId, UUID session) {
        loginSessionRepository.close(userId, session);
    }

    @Override
    public void closeAll(long userId) {
        loginSessionRepository.closeAll(userId);
    }

    @Override
    public void closeOthers(long userId, UUID except) {
        loginSessionRepository.closeOthers(userId, except);
    }
}
