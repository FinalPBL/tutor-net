package com.tutornet.profile.application.port.in;

import com.tutornet.profile.application.port.in.command.Commands.*;
import com.tutornet.profile.domain.profile.Profile.*;
import com.tutornet.profile.domain.shared.Values.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;

public interface DetailsServicePort {
    Object list(UUID u, boolean e, UUID id);

    Object list(UUID u, boolean e, UUID id, int page, int size);

    Object rates(UUID u);

    Object areas(UUID u);

    Object areas(UUID u, int page, int size);

    Object save(UUID user, boolean education, UUID id, DetailPatch c);

    void delete(UUID user, boolean education, UUID id);

    Object rate(UUID user, String unit, BigDecimal amount);

    void deleteRate(UUID user, String unit);

    Object areas(UUID user, List<UUID> ids);
}
