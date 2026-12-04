package com.ducami.auth.application.port.in;

import com.ducami.auth.application.port.in.result.TokenResult;
import java.util.UUID;

public interface SessionUseCase {
    TokenResult refresh(String token);

    void logout(long userId, UUID sessionId);
}
