package com.tutornet.messaging.infrastructure;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Optional Firebase signer configuration for non-Google runtimes such as AWS. */
@ConfigurationProperties("messaging.firebase")
public record MessagingFirebaseProperties(
        boolean enabled,
        String projectId,
        String credentialsFile,
        String firestoreEmulatorHost,
        String serviceAccountId) {

    public MessagingFirebaseProperties {
        projectId = projectId == null ? "" : projectId;
        credentialsFile = credentialsFile == null ? "" : credentialsFile;
        firestoreEmulatorHost = firestoreEmulatorHost == null ? "" : firestoreEmulatorHost;
        serviceAccountId = serviceAccountId == null ? "" : serviceAccountId;
    }
}
