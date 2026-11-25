package com.tutornet.profile.adapter.out.storage;

import com.tutornet.profile.application.port.out.FileLifecycle;
import com.tutornet.profile.application.port.out.UploadFile;
import com.tutornet.profile.platform.id.IdGenerator;
import jakarta.persistence.EntityManager;
import java.util.*;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.*;

@Component
public class TransactionalFileLifecycle implements FileLifecycle {
    private final ObjectStorage storage;
    private final EntityManager db;

    private final IdGenerator ids;

    public TransactionalFileLifecycle(ObjectStorage storage, EntityManager db, IdGenerator ids) {
        this.ids = ids;
        this.storage = storage;
        this.db = db;
    }

    public String upload(UUID user, UploadFile file, boolean certificate, String old) {
        var data = FileValidation.read(file, certificate);
        db.createNativeQuery("SELECT pg_advisory_xact_lock_shared(782304)").getSingleResult();
        String key = "profiles/" + user + "/" + ids.nextId();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) remove(key);
                else remove(old);
            }
        });
        storage.put(key, data.bytes(), data.contentType());
        return key;
    }

    private void remove(String key) {
        try {
            storage.remove(key);
        } catch (Exception e) {
            org.slf4j.LoggerFactory.getLogger(getClass()).warn("Object cleanup deferred to sweeper");
        }
    }

    public void deleteAfterCommit(String key) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            public void afterCommit() {
                remove(key);
            }
        });
    }

    public com.tutornet.profile.application.port.in.dto.Responses.FileUrl url(String key) {
        var result = storage.url(key);
        return new com.tutornet.profile.application.port.in.dto.Responses.FileUrl(
                (String) result.get("url"), (String) result.get("expiresAt"));
    }
}
