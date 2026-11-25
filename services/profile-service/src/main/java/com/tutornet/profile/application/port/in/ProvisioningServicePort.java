package com.tutornet.profile.application.port.in;

import com.tutornet.profile.application.port.in.command.CreatedEvent;
import com.tutornet.profile.application.port.in.command.ProvisionedEvent;

public interface ProvisioningServicePort {
    void provision(ProvisionedEvent event);

    void provision(CreatedEvent event);
}
