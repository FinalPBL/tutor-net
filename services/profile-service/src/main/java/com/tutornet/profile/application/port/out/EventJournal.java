package com.tutornet.profile.application.port.out;

import com.tutornet.profile.domain.shared.ProfileChanged;
import com.tutornet.profile.domain.shared.TutorVerificationDecided;
import com.tutornet.profile.domain.profile.Profile;

public interface EventJournal {
    void append(ProfileChanged event);

    void appendDecision(TutorVerificationDecided event);

    void appendSearchSnapshot(Profile.State profile);
}
