package com.example.ecommerce;

import com.tngtech.archunit.core.domain.JavaClass;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

/**
 * Verifies the bounded-context boundaries with Spring Modulith: no module cycles and no access to
 * another module's internals. The composition root and the shared library are excluded because they
 * are infrastructure, not business modules.
 */
class ModularityTest {

    private static final ApplicationModules MODULES = ApplicationModules.of(
            EcommerceApplication.class,
            JavaClass.Predicates.resideInAnyPackage(
                    "com.example.ecommerce.bootstrap..",
                    "com.example.ecommerce.shared.."));

    @Test
    void verifiesModuleStructure() {
        MODULES.verify();
    }
}
