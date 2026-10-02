package com.tutornet.identity;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

class CleanArchitectureTest {
    private final JavaClasses classes = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("com.tutornet.identity");

    @Test
    void domainDoesNotDependOnOuterLayers() {
        noClasses()
                .that()
                .resideInAPackage("..domain..")
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage("..application..", "..adapter..", "..infrastructure..", "..platform..")
                .allowEmptyShould(true)
                .check(classes);
    }

    @Test
    void domainFrameworkDependencyIsLimitedToRetainedJpaMapping() {
        noClasses()
                .that()
                .resideInAPackage("..domain..")
                .should()
                .dependOnClassesThat(com.tngtech.archunit.base.DescribedPredicate.describe(
                        "framework outside the owner-approved JPA mapping", dependency -> {
                            String name = dependency.getName();
                            return (name.startsWith("org.springframework.")
                                            && !name.equals("org.springframework.data.domain.Persistable"))
                                    || (name.startsWith("jakarta.") && !name.startsWith("jakarta.persistence."))
                                    || (name.startsWith("org.hibernate.")
                                            && !name.startsWith("org.hibernate.annotations."));
                        }))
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
                .resideInAnyPackage(
                        "com.tutornet.identity.domain..",
                        "com.tutornet.identity.identity.domain..",
                        "com.tutornet.identity.authorization.domain..")
                .allowEmptyShould(true)
                .check(classes);
    }
}
