package com.ducami.auth.adapter.out.persistence;

import com.ducami.auth.adapter.out.persistence.repository.EmailChallengeRepository;
import com.ducami.auth.application.port.out.EmailChallengePort;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class EmailChallengePersistenceAdapter implements EmailChallengePort {
    private final EmailChallengeRepository emailChallengeRepository;

    @Override
    public void replaceCode(String email, String digest, Instant until) {
        emailChallengeRepository.replaceCode(email, digest, until);
    }

    @Override
    public boolean verifyCode(String email, String digest, String proof, Instant now) {
        return emailChallengeRepository.verify(email, digest, proof, now) == 1;
    }

    @Override
    public boolean consumeProof(String email, String digest, Instant now) {
        return emailChallengeRepository.consume(email, digest, now) == 1;
    }

    @Override
    public void deleteByEmail(String email) {
        emailChallengeRepository.deleteForEmail(email);
    }
}
