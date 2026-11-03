package com.tutornet.profile.adapter.out.messaging;

import com.tutornet.profile.application.port.out.EventJournal;
import com.tutornet.profile.domain.shared.ProfileChanged;
import com.tutornet.profile.platform.web.error.ConfigurationException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnMissingBean(EventJournal.class)
public class NoopEventJournal implements EventJournal {
    @Override
    public void append(ProfileChanged event) {
        throw new ConfigurationException(
                "Profile event publication is required but disabled; platform.messaging.outbox.enabled=true is required.");
    }
}
