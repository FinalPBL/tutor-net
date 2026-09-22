package com.tutornet.profile.adapter.out.storage;

import jakarta.persistence.EntityManager;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Component
public class OrphanCleaner {
    private final EntityManager db;
    private final ObjectStorage storage;
    private final TransactionTemplate tx;
    private final long age;

    private final java.time.Clock clock;

    public OrphanCleaner(
            EntityManager db,
            ObjectStorage storage,
            PlatformTransactionManager tm,
            @Value("${profile.storage.cleanup-age-seconds:86400}") long age,
            java.time.Clock clock) {
        this.clock = clock;
        this.db = db;
        this.storage = storage;
        tx = new TransactionTemplate(tm);
        this.age = age;
        if (age < 60) throw new IllegalArgumentException("Cleanup grace must be >=60 seconds");
    }

    @Scheduled(
            initialDelayString = "${profile.storage.cleanup-delay-ms:3600000}",
            fixedDelayString = "${profile.storage.cleanup-delay-ms:3600000}")
    public void scheduled() {
        try {
            clean();
        } catch (Exception e) {
            org.slf4j.LoggerFactory.getLogger(getClass()).warn("Storage cleanup will retry");
        }
    }

    public void clean() {
        tx.executeWithoutResult(s -> {
            if (!Boolean.TRUE.equals(db.createNativeQuery("SELECT pg_try_advisory_xact_lock(782304)")
                    .getSingleResult())) return;
            for (String key : storage.olderThan(Instant.now(clock).minusSeconds(age))) {
                long count = ((Number) db.createNativeQuery(
                                        "SELECT (SELECT count(*) FROM user_profiles WHERE avatar_object_key=?1)+(SELECT count(*) FROM tutor_certificates WHERE object_key=?1)")
                                .setParameter(1, key)
                                .getSingleResult())
                        .longValue();
                if (count == 0) storage.remove(key);
            }
        });
    }
}
