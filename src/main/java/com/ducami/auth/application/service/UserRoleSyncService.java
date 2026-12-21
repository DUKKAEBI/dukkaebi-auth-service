package com.ducami.auth.application.service;

import com.ducami.auth.application.port.out.RefreshTokenPort;
import com.ducami.auth.application.port.out.UserRolePort;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UserRoleSyncService {

    private final UserRolePort userRolePort;
    private final RefreshTokenPort refreshTokenPort;

    // Redis failure rolls back the claim, so another run can retry it.
    @Scheduled(fixedDelayString = "PT1S")
    @Transactional
    public void synchronize() {
        for (long userId : userRolePort.claimChangedUsers()) {
            refreshTokenPort.invalidateStaleRoles(userId, userRolePort.findRolesByUserId(userId));
        }
    }
}
