package com.ducami.auth.application.service;

import static com.ducami.auth.domain.exception.AuthStatusCode.PASSWORD_INCORRECT;
import static com.ducami.auth.domain.exception.AuthStatusCode.SESSION_INVALID;

import com.ducami.auth.application.port.in.AvailabilityQuery;
import com.ducami.auth.application.port.in.UserSummaryQuery;
import com.ducami.auth.application.port.in.UserUseCase;
import com.ducami.auth.application.port.in.result.UserResult;
import com.ducami.auth.application.port.out.EmailChallengePort;
import com.ducami.auth.application.port.out.LoadUserPort;
import com.ducami.auth.application.port.out.PublishUserUpdatePort;
import com.ducami.auth.application.port.out.RefreshTokenPort;
import com.ducami.auth.application.port.out.SaveUserPort;
import com.ducami.auth.application.port.out.UserRolePort;
import com.ducami.auth.domain.event.UserUpdatedEvent;
import com.ducami.auth.domain.model.User;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class UserService implements UserUseCase, AvailabilityQuery, UserSummaryQuery {
    private final LoadUserPort loadUserPort;
    private final SaveUserPort saveUserPort;
    private final UserRolePort userRolePort;
    private final EmailVerificationService emailVerificationService;
    private final EmailChallengePort emailChallengePort;
    private final RefreshTokenPort refreshTokenPort;
    private final PasswordEncoder passwordEncoder;
    private final PublishUserUpdatePort publishUserUpdatePort;

    @Override
    @Transactional(readOnly = true)
    public boolean available(Field field, String value) {
        return switch (field) {
            case LOGIN_ID -> loadUserPort.findByLoginId(value).isEmpty();
            case NICKNAME -> !loadUserPort.existsByNickname(value);
            case EMAIL -> loadUserPort.findByEmail(User.normalizeEmail(value)).isEmpty();
        };
    }

    @Override
    @Transactional(readOnly = true)
    public UserResult getUser(long userId) {
        var user = loadUserPort.findById(userId).orElseThrow(SESSION_INVALID::failure);
        var assigned = userRolePort.findRolesByUserId(user.id());
        if (assigned.isEmpty()) {
            throw SESSION_INVALID.failure();
        }
        return UserResult.from(user, assigned);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UserSummary> findUserSummary(long userId) {
        return loadUserPort
                .findById(userId)
                .map(user -> new UserSummary(user.id(), user.nickname()));
    }

    private User lock(long userId) {
        return loadUserPort.findByIdForUpdate(userId).orElseThrow(SESSION_INVALID::failure);
    }

    @Override
    public void changeNickname(long userId, String nickname) {
        var user = lock(userId);
        if (user.nickname().equals(nickname)) {
            return;
        }
        saveUserPort.changeNickname(user.id(), nickname);
        publishUserUpdatePort.publish(new UserUpdatedEvent(user.id(), nickname));
    }

    @Override
    public void changeEmail(long userId, String address, String proof) {
        var user = lock(userId);
        String email = User.normalizeEmail(address);
        emailVerificationService.consumeProof(email, proof);
        saveUserPort.changeEmail(user.id(), email);
    }

    private void checkPassword(User user, String current) {
        if (!passwordEncoder.matches(current, user.password())) {
            throw PASSWORD_INCORRECT.failure();
        }
    }

    @Override
    public void changePassword(long userId, UUID session, String current, String next) {
        var user = lock(userId);
        checkPassword(user, current);
        saveUserPort.changePassword(user.id(), passwordEncoder.encode(next));
        refreshTokenPort.closeOthers(userId, session);
    }

    @Override
    public void withdraw(long userId, String password) {
        var user = lock(userId);
        checkPassword(user, password);
        emailChallengePort.deleteByEmail(user.email());
        refreshTokenPort.closeAll(user.id());
        saveUserPort.delete(user.id());
    }
}
