package com.tutornet.socialgraph.adapter.out.persistence;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.verify;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

@ExtendWith(MockitoExtension.class)
class JdbcSocialGraphRepositoryTest {
    private static final UUID ACTOR = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Mock
    private JdbcTemplate jdbc;

    @Test
    void bindsLargePageOffsetAsLongWithoutIntegerOverflow() {
        doReturn(List.of())
                .when(jdbc)
                .query(
                        anyString(),
                        org.mockito.ArgumentMatchers.<RowMapper<UUID>>any(),
                        eq(ACTOR),
                        eq(21),
                        eq(2_147_483_660L));

        new JdbcSocialGraphRepository(jdbc).findFollowing(ACTOR, 107_374_183, 20);

        verify(jdbc)
                .query(
                        anyString(),
                        org.mockito.ArgumentMatchers.<RowMapper<UUID>>any(),
                        eq(ACTOR),
                        eq(21),
                        eq(2_147_483_660L));
    }
}
