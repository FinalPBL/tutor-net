package com.tutornet.profile.application.port.out;

import com.tutornet.profile.domain.shared.ProfileChanged;

public interface EventJournal {
    void append(ProfileChanged event);
}
