package com.tutornet.socialcontent;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import org.junit.jupiter.api.Test;

class CleanArchitectureTest {
    private final JavaClasses classes = new ClassFileImporter().importPackages("com.tutornet.socialcontent");

    @Test
    void domainIsFrameworkIndependent() {
        noClasses()
                .that()
                .resideInAPackage("..domain..")
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage(
                        "org.springframework..",
                        "jakarta..",
                        "..application..",
                        "..adapter..",
                        "..infrastructure..",
                        "..platform..")
                .allowEmptyShould(true)
                .check(classes);
    }

    @Test
    void applicationDoesNotDependOnOuterLayers() {
        noClasses()
                .that()
                .resideInAPackage("..application..")
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage(
                        "..adapter..",
                        "..infrastructure..",
                        "..platform..",
                        "org.springframework.web..",
                        "org.springframework.data..",
                        "org.springframework.security..",
                        "jakarta.persistence..",
                        "jakarta.servlet..")
                .allowEmptyShould(true)
                .check(classes);
    }

    @Test
    void inboundAdaptersDoNotReachIntoOutboundAdapters() {
        noClasses()
                .that()
                .resideInAPackage("..adapter.in..")
                .should()
                .dependOnClassesThat()
                .resideInAPackage("..adapter.out..")
                .allowEmptyShould(true)
                .check(classes);
    }

    @Test
    void outboundAdaptersDoNotDependOnInboundAdapters() {
        noClasses()
                .that()
                .resideInAPackage("..adapter.out..")
                .should()
                .dependOnClassesThat()
                .resideInAPackage("..adapter.in..")
                .allowEmptyShould(true)
                .check(classes);
    }

    @Test
    void controllersLiveInInboundWebAdapter() {
        classes()
                .that()
                .haveSimpleNameEndingWith("Controller")
                .and()
                .areNotNestedClasses()
                .should()
                .resideInAPackage("..adapter.in.web..")
                .check(classes);
    }

    @Test
    void useCasesLiveInApplicationUsecasePackage() {
        classes()
                .that()
                .haveSimpleNameEndingWith("UseCase")
                .should()
                .resideInAPackage("..application.usecase..")
                .allowEmptyShould(true)
                .check(classes);
    }

    @Test
    void applicationDoesNotDependOnKafkaApis() {
        noClasses()
                .that()
                .resideInAPackage("..application..")
                .should()
                .dependOnClassesThat()
                .resideInAPackage("org.springframework.kafka..")
                .allowEmptyShould(true)
                .check(classes);
    }

    @Test
    void inboundWebAdaptersDoNotDependOnPersistenceOrKafkaApis() {
        noClasses()
                .that()
                .resideInAPackage("..adapter.in.web..")
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage(
                        "org.springframework.data..", "jakarta.persistence..", "org.springframework.kafka..")
                .allowEmptyShould(true)
                .check(classes);
    }

    @Test
    void platformDoesNotDependOnBusinessDomainPackages() {
        noClasses()
                .that()
                .resideInAPackage("..platform..")
                .should()
                .dependOnClassesThat()
                .resideInAPackage("com.tutornet.socialcontent.domain..")
                .allowEmptyShould(true)
                .check(classes);
    }
}
