package com.example.ecommerce.archtestfixture.domain;

import org.springframework.stereotype.Component;

/**
 * Deliberate architecture violation, used only by {@code ArchitectureTest} to prove the
 * domain-purity rule actually fails when it should. Never referenced by production code.
 */
@Component
public class DeliberateViolation {
}
