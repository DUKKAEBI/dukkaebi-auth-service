package com.ducami.auth.application.port.in;

import java.util.Optional;

public interface UserSummaryQuery {

    Optional<UserSummary> findUserSummary(long userId);

    public record UserSummary(long id, String nickname) {}
}
