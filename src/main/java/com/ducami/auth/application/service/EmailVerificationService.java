package com.ducami.auth.application.service;

import static com.ducami.auth.domain.exception.AuthStatusCode.EMAIL_IN_USE;
import static com.ducami.auth.domain.exception.AuthStatusCode.VERIFICATION_INVALID;

import com.ducami.auth.application.auth.CredentialTokens;
import com.ducami.auth.application.port.in.EmailVerificationUseCase;
import com.ducami.auth.application.port.out.AuthMailPort;
import com.ducami.auth.application.port.out.EmailChallengePort;
import com.ducami.auth.application.port.out.LoadUserPort;
import com.ducami.auth.domain.model.User;
import java.time.Clock;
import java.time.Duration;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class EmailVerificationService implements EmailVerificationUseCase {
    private final LoadUserPort loadUserPort;
    private final EmailChallengePort emailChallengePort;
    private final AuthMailPort authMailPort;
    private final Clock clock;

    @Override
    public void sendCode(String address) {
        String email = User.normalizeEmail(address);
        if (loadUserPort.findByEmail(email).isPresent()) {
            throw EMAIL_IN_USE.failure();
        }
        String code = CredentialTokens.emailCode();
        emailChallengePort.replaceCode(
                email, CredentialTokens.digest(code), clock.instant().plus(Duration.ofMinutes(10)));
        authMailPort.verification(email, code);
    }

    @Override
    public String verifyCode(String email, String code) {
        String proof = CredentialTokens.randomToken();
        String codeDigest = CredentialTokens.digest(code.strip().toUpperCase(Locale.ROOT));
        if (!emailChallengePort.verifyCode(
                User.normalizeEmail(email),
                codeDigest,
                CredentialTokens.digest(proof),
                clock.instant())) {
            throw VERIFICATION_INVALID.failure();
        }
        return proof;
    }

    public void consumeProof(String email, String proof) {
        if (!emailChallengePort.consumeProof(
                email, CredentialTokens.digest(proof), clock.instant())) {
            throw VERIFICATION_INVALID.failure();
        }
    }
}
