package com.ducami.auth.application.port.out;

import java.time.Instant;

public interface ExpiredCredentialsPort {
    void deleteExpired(Instant now);
}
