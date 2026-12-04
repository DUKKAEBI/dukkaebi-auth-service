package com.ducami.auth.application.port.out;

import com.ducami.auth.domain.event.UserUpdatedEvent;

public interface PublishUserUpdatePort {

    void publish(UserUpdatedEvent event);
}
