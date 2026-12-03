package com.tutornet.profile.application.port.out;

import com.tutornet.profile.domain.shared.ProfileChanged;
import com.tutornet.profile.domain.shared.TutorVerificationDecided;

public interface EventJournal {
    void append(ProfileChanged event);

    void appendDecision(TutorVerificationDecided event);
}
