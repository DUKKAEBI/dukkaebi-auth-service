package com.ducami.auth.domain.event;

public record UserUpdatedEvent(long userId, String nickname) {}
