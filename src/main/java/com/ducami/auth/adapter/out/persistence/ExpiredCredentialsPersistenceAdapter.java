package com.ducami.auth.adapter.out.persistence;

import com.ducami.auth.adapter.out.persistence.repository.EmailChallengeRepository;
import com.ducami.auth.adapter.out.persistence.repository.LoginSessionRepository;
import com.ducami.auth.adapter.out.persistence.repository.UserRepository;
import com.ducami.auth.application.port.out.ExpiredCredentialsPort;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ExpiredCredentialsPersistenceAdapter implements ExpiredCredentialsPort {
    private final LoginSessionRepository loginSessionRepository;
    private final EmailChallengeRepository emailChallengeRepository;
    private final UserRepository userRepository;

    @Override
    public void deleteExpired(Instant now) {
        emailChallengeRepository.deleteExpired(now);
        loginSessionRepository.deleteExpired(now);
        userRepository.clearExpiredResets(now);
    }
}
