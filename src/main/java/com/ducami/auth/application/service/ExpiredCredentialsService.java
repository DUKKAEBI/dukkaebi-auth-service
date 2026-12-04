package com.ducami.auth.application.service;

import com.ducami.auth.application.port.out.ExpiredCredentialsPort;
import java.time.Clock;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ExpiredCredentialsService {
    private final ExpiredCredentialsPort expiredCredentialsPort;
    private final Clock clock;

    @Scheduled(fixedDelayString = "PT1H", initialDelayString = "PT1H")
    @Transactional
    public void removeExpired() {
        expiredCredentialsPort.deleteExpired(clock.instant());
    }
}
