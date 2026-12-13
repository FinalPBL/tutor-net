package com.tutornet.notification;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class MigrationOrderingTest {
    @Test
    void pushMigrationsFollowAppliedNotificationAndInboxVersions() {
        Path core = Path.of("src/main/resources/db/migration/core");
        assertTrue(Files.exists(core.resolve("V301__push_device_tokens.sql")));
        assertTrue(Files.exists(core.resolve("V302__notification_push_deliveries.sql")));
        assertTrue(Files.exists(core.resolve("V303__notification_push_suppressed_status.sql")));
        assertFalse(Files.exists(core.resolve("V3__push_device_tokens.sql")));
    }
}
