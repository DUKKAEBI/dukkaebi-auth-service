package com.ducami.auth.application.port.in;

public interface AvailabilityQuery {
    enum Field {
        LOGIN_ID,
        NICKNAME,
        EMAIL
    }

    boolean available(Field field, String value);
}
