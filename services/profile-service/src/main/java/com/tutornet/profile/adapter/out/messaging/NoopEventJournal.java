package com.tutornet.profile.adapter.out.messaging;

import com.tutornet.profile.application.port.out.EventJournal;
import com.tutornet.profile.domain.profile.Profile;
import com.tutornet.profile.domain.shared.ProfileChanged;
import com.tutornet.profile.domain.shared.TutorVerificationDecided;
import com.tutornet.profile.platform.web.error.ConfigurationException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "platform.messaging.outbox.enabled", havingValue = "false", matchIfMissing = true)
public class NoopEventJournal implements EventJournal {
    @Override
    public void append(ProfileChanged event) {
        throw publicationDisabled();
    }

    @Override
    public void appendDecision(TutorVerificationDecided event) {
        throw publicationDisabled();
    }

    @Override
    public void appendSearchSnapshot(Profile.State profile) {
        throw publicationDisabled();
    }

    private ConfigurationException publicationDisabled() {
        return new ConfigurationException(
                "Profile event publication is required but disabled; platform.messaging.outbox.enabled=true is required.");
    }
}
