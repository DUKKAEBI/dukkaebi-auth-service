package com.ducami.auth.adapter.out.messaging;

import com.ducami.auth.application.port.out.PublishUserUpdatePort;
import com.ducami.auth.domain.event.UserUpdatedEvent;
import com.ducami.contracts.user.v1.UserUpdate;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class UserUpdateEventPublisher implements PublishUserUpdatePort {

    private final ApplicationEventPublisher events;

    @Override
    public void publish(UserUpdatedEvent event) {
        events.publishEvent(new UserUpdate(event.userId(), event.nickname()));
    }
}
