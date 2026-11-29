package com.tutornet.marketplace.platform.grpc;

import com.tutornet.marketplace.adapter.out.grpc.SkillValidationGrpcClient;
import com.tutornet.marketplace.application.port.out.ActiveSubjectGradeValidationPort;
import com.tutornet.marketplace.platform.configuration.SkillGrpcClientProperties;
import com.tutornet.marketplace.platform.web.error.ConfigurationException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(SkillGrpcClientProperties.class)
public class SkillGrpcClientConfiguration {
    @Bean(destroyMethod = "close")
    @ConditionalOnProperty(name = "tutornet.grpc.skill.enabled", havingValue = "true")
    SkillValidationGrpcClient skillValidationClient(SkillGrpcClientProperties properties) {
        validate(properties);
        return new SkillValidationGrpcClient(properties);
    }

    @Bean
    @Profile("!prod & !production & !aws-demo")
    @ConditionalOnProperty(name = "tutornet.grpc.skill.enabled", havingValue = "false", matchIfMissing = true)
    ActiveSubjectGradeValidationPort disabledSkillValidationClient() {
        return (subjectId, gradeId) -> {};
    }

    private static void validate(SkillGrpcClientProperties p) {
        if (p.target() == null || p.target().isBlank() || p.target().contains("://"))
            throw new ConfigurationException("Skill gRPC target must be a private host:port target.");
        if (p.deadline() == null
                || p.deadline().isZero()
                || p.deadline().isNegative()
                || p.deadline().compareTo(java.time.Duration.ofSeconds(5)) > 0)
            throw new ConfigurationException("Skill gRPC deadline must be > 0 and <= 5 seconds.");
        if (p.maxRetries() < 0 || p.maxRetries() > 2)
            throw new ConfigurationException("Skill gRPC max retries must be between 0 and 2.");
        for (String file : new String[] {p.certificateChain(), p.privateKey(), p.trustCertificateCollection()}) {
            if (file == null || file.isBlank() || !Files.isRegularFile(Path.of(file)))
                throw new ConfigurationException("Skill gRPC mTLS material is required when enabled.");
        }
        if (p.clientIdentity() == null || p.clientIdentity().isBlank())
            throw new ConfigurationException("Skill gRPC client identity is required when enabled.");
    }
}
