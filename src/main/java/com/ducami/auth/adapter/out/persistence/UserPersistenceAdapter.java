package com.ducami.auth.adapter.out.persistence;

import com.ducami.auth.adapter.out.persistence.entity.UserEntity;
import com.ducami.auth.adapter.out.persistence.repository.UserRepository;
import com.ducami.auth.application.port.out.LoadUserPort;
import com.ducami.auth.application.port.out.PasswordResetPort;
import com.ducami.auth.application.port.out.SaveUserPort;
import com.ducami.auth.domain.exception.AuthStatusCode;
import com.ducami.auth.domain.model.User;
import java.time.Instant;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class UserPersistenceAdapter implements LoadUserPort, SaveUserPort, PasswordResetPort {
    private final UserRepository userRepository;

    @Override
    public Optional<User> findByLoginIdForUpdate(String loginId) {
        return userRepository.findByLoginIdForUpdate(loginId).map(UserEntity::toDomain);
    }

    @Override
    public Optional<User> findByLoginId(String loginId) {
        return userRepository.findByLoginId(loginId).map(UserEntity::toDomain);
    }

    @Override
    public Optional<User> findByEmail(String email) {
        return userRepository.findByEmail(email).map(UserEntity::toDomain);
    }

    @Override
    public Optional<User> findById(long id) {
        return userRepository.findById(id).map(UserEntity::toDomain);
    }

    @Override
    public Optional<User> findByIdForUpdate(long id) {
        return userRepository.findByIdForUpdate(id).map(UserEntity::toDomain);
    }

    @Override
    public boolean existsByNickname(String nickname) {
        return userRepository.existsByNickname(nickname);
    }

    @Override
    public User save(User user) {
        try {
            return userRepository.saveAndFlush(new UserEntity(user)).toDomain();
        } catch (DataIntegrityViolationException ex) {
            throw translateUnique(ex, AuthStatusCode.AUTH_CONFLICT);
        }
    }

    @Override
    public void changeNickname(long id, String nickname) {
        try {
            userRepository.getReferenceById(id).changeNickname(nickname);
            userRepository.flush();
        } catch (DataIntegrityViolationException ex) {
            throw translateUnique(ex, AuthStatusCode.AUTH_CONFLICT);
        }
    }

    @Override
    public void changeEmail(long id, String email) {
        try {
            userRepository.getReferenceById(id).changeEmail(email);
            userRepository.flush();
        } catch (DataIntegrityViolationException ex) {
            throw translateUnique(ex, AuthStatusCode.EMAIL_IN_USE);
        }
    }

    private static RuntimeException translateUnique(
            DataIntegrityViolationException ex, AuthStatusCode code) {
        if (ex.getCause() instanceof ConstraintViolationException violation
                && "23505".equals(violation.getSQLState())) {
            return code.failure();
        }
        return ex;
    }

    @Override
    public void changePassword(long id, String hash) {
        userRepository.getReferenceById(id).changePassword(hash);
    }

    @Override
    public void delete(long id) {
        userRepository.deleteById(id);
    }

    @Override
    public void saveReset(long id, String digest, Instant until) {
        userRepository.getReferenceById(id).requestReset(digest, until);
    }

    @Override
    public Optional<Long> findOwner(String digest) {
        return userRepository.findResetOwner(digest);
    }

    @Override
    public boolean consume(long id, String digest, Instant now) {
        return userRepository.consumeReset(id, digest, now) == 1;
    }
}
