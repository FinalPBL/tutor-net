package com.tutornet.notification.adapter.out.fcm;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("firebase")
public record FirebaseProperties(boolean enabled, String projectId, String credentialsFile) {}
