package com.company.microservice;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class MicroserviceTemplateApplication {
    public static void main(String[] args) {
        SpringApplication.run(MicroserviceTemplateApplication.class, args);
    }
}
