package com.ducami.auth.application.port.in.result;

public record TokenResult(String accessToken, String refreshToken) {
    @Override
    public String toString() {
        return "TokenResult[redacted]";
    }
}
