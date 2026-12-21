package com.ducami.auth.application.port.in;

import com.ducami.auth.application.port.in.result.TokenResult;
import java.util.UUID;

public interface TokenUseCase {
    TokenResult refresh(String refreshToken);

    void logout(long userId, UUID sessionId);
}
