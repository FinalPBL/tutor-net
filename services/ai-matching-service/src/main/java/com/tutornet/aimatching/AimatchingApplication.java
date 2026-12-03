package com.tutornet.aimatching;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class AimatchingApplication {
    public static void main(String[] args) {
        SpringApplication.run(AimatchingApplication.class, args);
    }
}
