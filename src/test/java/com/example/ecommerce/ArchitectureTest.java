package com.example.ecommerce;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * Executable form of the architecture rules in {@code docs/architecture}. These fail the build the
 * moment a layer boundary is crossed, which is the only way the rules stay true over time.
 */
class ArchitectureTest {

    private static final String ROOT = "com.example.ecommerce";

    /** Bounded contexts. {@code shared} is a library, {@code bootstrap}/{@code web} are adapters. */
    private static final List<String> MODULES = List.of(
            "cart", "catalogue", "checkout", "customer", "identity", "inventory", "order", "payment");

    private static JavaClasses classes;

    @BeforeAll
    static void importClasses() {
        classes = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages(ROOT);
    }

    @Test
    void domainDoesNotDependOnFrameworks() {
        ArchRule rule = noClasses()
                .that().resideInAPackage("..domain..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "org.springframework..",
                        "jakarta.persistence..",
                        "jakarta.validation..",
                        "org.hibernate..",
                        "org.apache.kafka..",
                        "com.fasterxml.jackson..",
                        "org.slf4j..")
                .because("the domain must be plain Java so it can be reasoned about and tested in isolation");
        rule.check(classes);
    }

    @Test
    void applicationDoesNotDependOnFrameworksOrInfrastructure() {
        ArchRule rule = noClasses()
                .that().resideInAPackage("..application..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "org.springframework..",
                        "jakarta.persistence..",
                        "org.hibernate..",
                        "org.apache.kafka..",
                        "com.fasterxml.jackson..",
                        "..infrastructure..")
                .because("use cases depend on ports, and the framework is wired in bootstrap");
        rule.check(classes);
    }

    @Test
    void applicationIsNotAnnotatedAsASpringComponent() {
        ArchRule rule = noClasses()
                .that().resideInAPackage("..application..")
                .should().beAnnotatedWith("org.springframework.stereotype.Service")
                .orShould().beAnnotatedWith("org.springframework.stereotype.Component")
                .orShould().beAnnotatedWith("org.springframework.context.annotation.Configuration")
                .because("beans are declared explicitly in the bootstrap module");
        rule.check(classes);
    }

    @Test
    void transactionsAreDeclaredOnlyInInfrastructure() {
        ArchRule rule = methods()
                .that().areAnnotatedWith("org.springframework.transaction.annotation.Transactional")
                .or().areMetaAnnotatedWith("org.springframework.transaction.annotation.Transactional")
                .should().beDeclaredInClassesThat().resideInAPackage("..infrastructure..")
                .because("transaction boundaries are expressed with UnitOfWork in the application layer");
        rule.check(classes);
    }

    @Test
    void modulesOnlyReachEachOtherThroughTheirApiPackage() {
        for (String module : MODULES) {
            ArchRule rule = noClasses()
                    .that().resideOutsideOfPackage("..ecommerce." + module + "..")
                    // bootstrap is the composition root and web is the inbound HTTP adapter: both
                    // are allowed to see module internals in order to construct and drive the graph.
                    .and().resideOutsideOfPackage("..ecommerce.bootstrap..")
                    .and().resideOutsideOfPackage("..ecommerce.web..")
                    .should().dependOnClassesThat().resideInAnyPackage(
                            "..ecommerce." + module + ".domain..",
                            "..ecommerce." + module + ".application..",
                            "..ecommerce." + module + ".infrastructure..")
                    .because("the " + module + " context is only reachable through its published api package");
            rule.check(classes);
        }
    }

    @Test
    void domainHasNoNonDeterminism() {
        ArchRule rule = noClasses()
                .that().resideInAPackage("..domain..")
                .should().callMethod(java.util.UUID.class, "randomUUID")
                .orShould().callMethod(java.time.Instant.class, "now")
                .orShould().callMethod(java.time.LocalDateTime.class, "now")
                .orShould().callMethod(System.class, "currentTimeMillis")
                .because("ids and timestamps are injected so the domain stays deterministic and testable");
        rule.check(classes);
    }

    @Test
    void boundedContextsAreFreeOfCycles() {
        ArchRule rule = com.tngtech.archunit.library.dependencies.SlicesRuleDefinition
                .slices().matching("com.example.ecommerce.(*)..")
                .should().beFreeOfCycles()
                .because("a cycle between bounded contexts means the boundaries are wrong");
        rule.check(classes);
    }

    @Test
    void webLayerDoesNotDependOnInfrastructure() {
        ArchRule rule = noClasses()
                .that().resideInAPackage("..web..")
                .should().dependOnClassesThat().resideInAPackage("..infrastructure..")
                .because("controllers talk to use cases and ports, never to adapters");
        rule.check(classes);
    }

    /**
     * Meta-test: a rule that cannot fail is not enforcement. This proves the domain-purity rule
     * rejects a deliberately violating class, so a misconfigured rule cannot silently pass.
     */
    @Test
    void domainPurityRuleRejectsADeliberateViolation() {
        JavaClasses violating = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("com.example.ecommerce.archtestfixture");

        ArchRule rule = noClasses()
                .that().resideInAPackage("..domain..")
                .should().dependOnClassesThat().resideInAnyPackage("org.springframework..");

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> rule.check(violating))
                .isInstanceOf(AssertionError.class);
    }
}
