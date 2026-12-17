package com.tutornet.review;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class MigrationOrderingTest {
    @Test
    void completedSessionMigrationFollowsAppliedOutboxVersion() {
        Path core = Path.of("src/main/resources/db/migration/core");
        assertTrue(Files.exists(core.resolve("V201__completed_session_eligibility.sql")));
        assertFalse(Files.exists(core.resolve("V3__completed_session_eligibility.sql")));
    }
}
