package com.tutornet.socialgraph;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class SocialgraphApplication {
    public static void main(String[] args) {
        SpringApplication.run(SocialgraphApplication.class, args);
    }
}
