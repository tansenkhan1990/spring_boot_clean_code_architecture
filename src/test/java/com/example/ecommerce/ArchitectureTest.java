package com.example.ecommerce;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.data.repository.Repository;

import java.util.ArrayList;
import java.util.List;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * Executable form of the architecture rules in {@code docs/architecture}. These fail the build the
 * moment a layer boundary is crossed, which is the only way the rules stay true over time.
 */
class ArchitectureTest {

    private static final String ROOT = "com.example.ecommerce";

    /** Bounded contexts. {@code shared} is a library, {@code bootstrap} is the composition root. */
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
                    // bootstrap is the composition root and is allowed to see the internals it wires.
                    .and().resideOutsideOfPackage("..ecommerce.bootstrap..")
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
    void webAdaptersDoNotReachIntoPersistenceOrGateways() {
        ArchRule rule = noClasses()
                .that().resideInAPackage("..infrastructure.web..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "..infrastructure.persistence..",
                        "..infrastructure.gateway..",
                        "..infrastructure.messaging..",
                        "..infrastructure.ratelimit..",
                        "..infrastructure.outbox..",
                        "..infrastructure.inbox..",
                        "..infrastructure.idempotency..",
                        "..infrastructure.security..")
                .because("controllers talk to use cases and published contracts, never to adapters");
        rule.check(classes);
    }

    @Test
    void controllersResideInWebAdapters() {
        ArchRule rule = classes()
                .that().areAnnotatedWith("org.springframework.web.bind.annotation.RestController")
                .should().resideInAPackage("..infrastructure.web..")
                .because("inbound HTTP adapters belong to the module that owns the endpoint");
        rule.check(classes);
    }

    @Test
    void jpaEntitiesResideInInfrastructure() {
        ArchRule rule = classes()
                .that().areAnnotatedWith("jakarta.persistence.Entity")
                .should().resideInAPackage("..infrastructure..")
                .because("JPA entities are adapter detail and must never leak into domain or application");
        rule.check(classes);
    }

    @Test
    void springDataRepositoriesResideInInfrastructure() {
        ArchRule rule = classes()
                .that().areAssignableTo(Repository.class)
                .should().resideInAPackage("..infrastructure..")
                .because("Spring Data interfaces are persistence adapters, not application ports");
        rule.check(classes);
    }

    @Test
    void applicationDoesNotMakeOutboundHttpCalls() {
        ArchRule rule = noClasses()
                .that().resideInAPackage("..application..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "java.net.http..",
                        "org.springframework.web.client..",
                        "org.springframework.web.reactive..",
                        "org.apache.http..")
                .because("outbound calls go through a port, so the provider and its transport stay replaceable");
        rule.check(classes);
    }

    @Test
    void sharedLibraryDoesNotDependOnBusinessModules() {
        ArchRule rule = noClasses()
                .that().resideInAPackage("..shared..")
                .should().dependOnClassesThat().resideInAnyPackage(modulePackages())
                .because("shared is a library; depending on a module would invert ownership and create cycles");
        rule.check(classes);
    }

    @Test
    void apiPackagesExposeOnlyInterfacesAndRecords() {
        ArchRule rule = classes()
                .that().resideInAPackage("..api..")
                .should(beContractType())
                .because("a published contract must be a type callers can implement or read, not an implementation");
        rule.check(classes);
    }

    @Test
    void apiPackagesDoNotDependOnModuleInternals() {
        ArchRule rule = noClasses()
                .that().resideInAPackage("..api..")
                .should().dependOnClassesThat().resideInAnyPackage(moduleInternals())
                .because("an api type that references its own aggregate leaks the internal model into the contract");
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

    private static ArchCondition<JavaClass> beContractType() {
        return new ArchCondition<>("be an interface, a record or an enum") {
            @Override
            public void check(JavaClass item, ConditionEvents events) {
                if (!item.isInterface() && !item.isRecord() && !item.isEnum()) {
                    events.add(SimpleConditionEvent.violated(item,
                            item.getName() + " is not an interface, record or enum"));
                }
            }
        };
    }

    private static String[] modulePackages() {
        List<String> packages = new ArrayList<>();
        for (String module : MODULES) {
            packages.add("..ecommerce." + module + "..");
        }
        return packages.toArray(String[]::new);
    }

    private static String[] moduleInternals() {
        List<String> packages = new ArrayList<>();
        for (String module : MODULES) {
            packages.add("..ecommerce." + module + ".domain..");
            packages.add("..ecommerce." + module + ".application..");
            packages.add("..ecommerce." + module + ".infrastructure..");
        }
        return packages.toArray(String[]::new);
    }
}
