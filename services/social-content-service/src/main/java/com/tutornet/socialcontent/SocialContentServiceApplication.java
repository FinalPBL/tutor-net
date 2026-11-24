package com.tutornet.socialcontent;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class SocialContentServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(SocialContentServiceApplication.class, args);
    }
}
