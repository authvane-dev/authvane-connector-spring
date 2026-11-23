package com.company.uaa.sample;

import static org.assertj.core.api.Assertions.assertThat;

import com.company.uaa.connector.catalog.PermissionCatalog;
import com.company.uaa.connector.catalog.PermissionCatalogHolder;
import com.company.uaa.connector.catalog.PermissionDefinition;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
        "uaa.connector.base-url=http://127.0.0.1:1",
        "uaa.connector.app-slug=acme",
        "uaa.connector.client-id=test",
        "uaa.connector.client-secret=test",
        "uaa.connector.permission-sync.enabled=false"
})
class SampleServiceApplicationTests {

    @Autowired
    private PermissionCatalogHolder catalogHolder;

    @Test
    void contextLoads() {
        assertThat(catalogHolder).isNotNull();
    }

    @Test
    void catalogContainsAllSevenPermissions() {
        PermissionCatalog catalog = catalogHolder.catalog();
        assertThat(catalog.names()).containsExactlyInAnyOrder(
                "invoice:read",
                "invoice:export",
                "invoice:create",
                "invoice:delete",
                "invoice:approve",
                "invoice:approve-large",
                "report:read"
        );
    }

    @Test
    void declaredAndClassLevelPermissionsProperlyConfigured() {
        PermissionCatalog catalog = catalogHolder.catalog();

        PermissionDefinition approveLarge = catalog.permissions().stream()
                .filter(p -> p.name().equals("invoice:approve-large"))
                .findFirst()
                .orElseThrow();
        assertThat(approveLarge.endpoints()).isEmpty();

        PermissionDefinition reportRead = catalog.permissions().stream()
                .filter(p -> p.name().equals("report:read"))
                .findFirst()
                .orElseThrow();
        assertThat(reportRead.group()).isEqualTo("Reports");
    }
}
