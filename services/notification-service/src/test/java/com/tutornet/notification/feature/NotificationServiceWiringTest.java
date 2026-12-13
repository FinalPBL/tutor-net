package com.tutornet.notification.feature;

import static org.assertj.core.api.Assertions.assertThat;

import com.tutornet.notification.application.port.out.NotificationRepositoryPort;
import com.tutornet.notification.application.usecase.NotificationService;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

class NotificationServiceWiringTest {

    private final ApplicationContextRunner context = new ApplicationContextRunner().withUserConfiguration(Config.class);

    @Test
    void springSelectsThePushAwareNotificationServiceConstructor() {
        context.run(application -> {
            assertThat(application.getStartupFailure()).isNull();
            assertThat(application).hasSingleBean(NotificationService.class);
        });
    }

    @Configuration(proxyBeanMethods = false)
    @Import(NotificationService.class)
    static class Config {
        @Bean
        NotificationRepositoryPort notifications() {
            return new NotificationRepositoryPort() {
                public boolean insertIfAbsent(com.tutornet.notification.domain.Notification notification) {
                    return true;
                }

                public boolean refreshUnreadChat(com.tutornet.notification.domain.Notification notification) {
                    return false;
                }

                public List<com.tutornet.notification.domain.Notification> findByRecipient(
                        UUID userId, int page, int size) {
                    return List.of();
                }

                public long countUnread(UUID userId) {
                    return 0;
                }

                public boolean markRead(UUID userId, UUID notificationId, java.time.Instant now) {
                    return true;
                }

                public void markAllRead(UUID userId, java.time.Instant now) {}
            };
        }

        @Bean
        Clock clock() {
            return Clock.systemUTC();
        }

        @Bean
        Supplier<UUID> ids() {
            return UUID::randomUUID;
        }
    }
}
