package com.tutornet.profile.application.port.in;

import com.tutornet.profile.application.port.in.command.ProvisionedEvent;

public interface ProvisioningServicePort {
    void provision(ProvisionedEvent event);
}
