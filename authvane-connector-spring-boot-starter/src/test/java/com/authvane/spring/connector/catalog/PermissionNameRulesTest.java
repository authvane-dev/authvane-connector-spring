package com.authvane.spring.connector.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class PermissionNameRulesTest {

    static Stream<String> validPermissionNames() {
        return Stream.of(
                "invoice:delete",
                "billing.invoice_export-v2",
                "a".repeat(150)
        );
    }

    @ParameterizedTest
    @MethodSource("validPermissionNames")
    void validNamesHaveNoViolations(String name) {
        PermissionDefinition def = new PermissionDefinition(name, "Invoices", "Description", List.of());
        assertThat(PermissionNameRules.violations(def)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Invoice:Delete",
            "invoice delete",
            "invoice/delete",
            ""
    })
    void invalidNamesProduceViolation(String name) {
        PermissionDefinition def = new PermissionDefinition(name, "Invoices", "Description", List.of());
        List<String> violations = PermissionNameRules.violations(def);
        assertThat(violations).hasSize(1);
        assertThat(violations.get(0)).contains("must match");
    }

    @Test
    void nameExceedingMaxLengthProducesViolation() {
        String name = "a".repeat(151);
        PermissionDefinition def = new PermissionDefinition(name, "Invoices", "Description", List.of());
        List<String> violations = PermissionNameRules.violations(def);
        assertThat(violations).hasSize(1);
        assertThat(violations.get(0)).contains("must match");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   "})
    void emptyOrBlankGroupProducesViolation(String group) {
        PermissionDefinition def = new PermissionDefinition("invoice:view", group, "Description", List.of());
        List<String> violations = PermissionNameRules.violations(def);
        assertThat(violations).hasSize(1);
        assertThat(violations.get(0)).contains("Group of permission");
    }

    @Test
    void groupExceedingMaxLengthProducesViolation() {
        String group = "g".repeat(101);
        PermissionDefinition def = new PermissionDefinition("invoice:view", group, "Description", List.of());
        List<String> violations = PermissionNameRules.violations(def);
        assertThat(violations).hasSize(1);
        assertThat(violations.get(0)).contains("Group of permission");
    }

    @Test
    void nullDescriptionIsValid() {
        PermissionDefinition def = new PermissionDefinition("invoice:view", "Invoices", null, List.of());
        assertThat(PermissionNameRules.violations(def)).isEmpty();
    }

    @Test
    void descriptionExceedingMaxLengthProducesViolation() {
        String description = "d".repeat(256);
        PermissionDefinition def = new PermissionDefinition("invoice:view", "Invoices", description, List.of());
        List<String> violations = PermissionNameRules.violations(def);
        assertThat(violations).hasSize(1);
        assertThat(violations.get(0)).contains("Description of permission");
    }
}
