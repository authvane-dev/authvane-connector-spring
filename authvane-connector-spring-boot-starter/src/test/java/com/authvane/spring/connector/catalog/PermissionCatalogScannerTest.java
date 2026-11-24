package com.authvane.spring.connector.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.authvane.spring.connector.catalog.fixtures.TestFixtures;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;

class PermissionCatalogScannerTest {

    private final PermissionCatalogScanner scanner = new PermissionCatalogScanner("General");

    private RequestMappingInfo mapping(String path, RequestMethod... methods) {
        return RequestMappingInfo.paths(path).methods(methods).build();
    }

    @Test
    void methodLevelAnnotationProducesSingleDefinitionAndRequirement() throws Exception {
        TestFixtures.SingleMethodController controller = new TestFixtures.SingleMethodController();
        Method method = controller.getClass().getMethod("deleteInvoice");
        RequestMappingInfo info = mapping("/invoices/{id}", RequestMethod.DELETE);
        Map<RequestMappingInfo, HandlerMethod> mappings = Map.of(info, new HandlerMethod(controller, method));

        PermissionCatalog catalog = scanner.scan(mappings, List.of(controller.getClass()));

        assertThat(catalog.permissions()).hasSize(1);
        PermissionDefinition def = catalog.permissions().get(0);
        assertThat(def.name()).isEqualTo("invoice:delete");
        assertThat(def.group()).isEqualTo("Invoices");
        assertThat(def.description()).isEqualTo("Delete invoice");
        assertThat(def.endpoints()).containsExactly(new EndpointRef("DELETE", "/invoices/{id}"));

        assertThat(catalog.requirements()).containsEntry(method, "invoice:delete");
        assertThat(catalog.unannotatedEndpoints()).isEmpty();
    }

    @Test
    void classLevelAnnotationAppliesToUnannotatedMethodsAndMethodOverridesClass() throws Exception {
        TestFixtures.ClassLevelController controller = new TestFixtures.ClassLevelController();
        Method listMethod = controller.getClass().getMethod("listOrders");
        Method viewMethod = controller.getClass().getMethod("viewOrder");
        Method pingMethod = controller.getClass().getMethod("ping");

        Map<RequestMappingInfo, HandlerMethod> mappings = Map.of(
                mapping("/orders", RequestMethod.GET), new HandlerMethod(controller, listMethod),
                mapping("/orders/{id}", RequestMethod.GET), new HandlerMethod(controller, viewMethod),
                mapping("/orders/ping", RequestMethod.GET), new HandlerMethod(controller, pingMethod)
        );

        PermissionCatalog catalog = scanner.scan(mappings, List.of(controller.getClass()));

        assertThat(catalog.permissions()).hasSize(2);
        assertThat(catalog.names()).containsExactlyInAnyOrder("order:manage", "order:view");
        assertThat(catalog.requirements()).containsEntry(listMethod, "order:manage");
        assertThat(catalog.requirements()).containsEntry(viewMethod, "order:view");
        assertThat(catalog.requirements()).doesNotContainKey(pingMethod);
        assertThat(catalog.unannotatedEndpoints()).isEmpty();
    }

    @Test
    void authenticatedOnlyOnMethodRemovesRequirementAndExcludesFromUnannotated() throws Exception {
        TestFixtures.ClassLevelController controller = new TestFixtures.ClassLevelController();
        Method listMethod = controller.getClass().getMethod("listOrders");
        Method viewMethod = controller.getClass().getMethod("viewOrder");
        Method pingMethod = controller.getClass().getMethod("ping");

        Map<RequestMappingInfo, HandlerMethod> mappings = Map.of(
                mapping("/orders", RequestMethod.GET), new HandlerMethod(controller, listMethod),
                mapping("/orders/{id}", RequestMethod.GET), new HandlerMethod(controller, viewMethod),
                mapping("/orders/ping", RequestMethod.GET), new HandlerMethod(controller, pingMethod)
        );

        PermissionCatalog catalog = scanner.scan(mappings, List.of(controller.getClass()));

        assertThat(catalog.requirements()).doesNotContainKey(pingMethod);
        assertThat(catalog.unannotatedEndpoints()).isEmpty();
    }

    @Test
    void groupHierarchyOrder() throws Exception {
        TestFixtures.GroupHierarchyController controller = new TestFixtures.GroupHierarchyController();
        Method m1 = controller.getClass().getMethod("m1");
        Method m2 = controller.getClass().getMethod("m2");
        Method m3 = controller.getClass().getMethod("m3");

        Map<RequestMappingInfo, HandlerMethod> mappings = Map.of(
                mapping("/group-test/1", RequestMethod.GET), new HandlerMethod(controller, m1),
                mapping("/group-test/2", RequestMethod.GET), new HandlerMethod(controller, m2),
                mapping("/group-test/3", RequestMethod.GET), new HandlerMethod(controller, m3)
        );

        PermissionCatalog catalog = scanner.scan(mappings, List.of(controller.getClass()));

        PermissionDefinition d1 = catalog.permissions().stream().filter(p -> p.name().equals("perm:one")).findFirst().orElseThrow();
        PermissionDefinition d2 = catalog.permissions().stream().filter(p -> p.name().equals("perm:two")).findFirst().orElseThrow();

        assertThat(d1.group()).isEqualTo("ExplicitGroup");
        assertThat(d2.group()).isEqualTo("CustomGroup");
    }

    @Test
    void sameNameInMultipleEndpointsMergesEndpoints() throws Exception {
        TestFixtures.SharedPermissionController controller = new TestFixtures.SharedPermissionController();
        Method ep1 = controller.getClass().getMethod("ep1");
        Method ep2 = controller.getClass().getMethod("ep2");

        Map<RequestMappingInfo, HandlerMethod> mappings = Map.of(
                mapping("/shared/endpoint1", RequestMethod.GET), new HandlerMethod(controller, ep1),
                mapping("/shared/endpoint2", RequestMethod.GET), new HandlerMethod(controller, ep2)
        );

        PermissionCatalog catalog = scanner.scan(mappings, List.of(controller.getClass()));

        assertThat(catalog.permissions()).hasSize(1);
        PermissionDefinition def = catalog.permissions().get(0);
        assertThat(def.name()).isEqualTo("shared:perm");
        assertThat(def.description()).isEqualTo("Shared Desc");
        assertThat(def.endpoints()).containsExactly(
                new EndpointRef("GET", "/shared/endpoint1"),
                new EndpointRef("GET", "/shared/endpoint2")
        );
    }

    @Test
    void sameNameDifferentGroupsThrowsIllegalStateException() throws Exception {
        TestFixtures.ConflictGroupController controller = new TestFixtures.ConflictGroupController();
        Method epA = controller.getClass().getMethod("epA");
        Method epB = controller.getClass().getMethod("epB");

        Map<RequestMappingInfo, HandlerMethod> mappings = Map.of(
                mapping("/conflict-group/a", RequestMethod.GET), new HandlerMethod(controller, epA),
                mapping("/conflict-group/b", RequestMethod.GET), new HandlerMethod(controller, epB)
        );

        assertThatThrownBy(() -> scanner.scan(mappings, List.of(controller.getClass())))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageStartingWith("Invalid Authvane permission annotations:")
                .hasMessageContaining("Permission 'conflict:perm' is declared with different groups");
    }

    @Test
    void invalidPermissionNameThrowsIllegalStateException() throws Exception {
        TestFixtures.InvalidNameController controller = new TestFixtures.InvalidNameController();
        Method badMethod = controller.getClass().getMethod("badName");

        Map<RequestMappingInfo, HandlerMethod> mappings = Map.of(
                mapping("/invalid-name", RequestMethod.GET), new HandlerMethod(controller, badMethod)
        );

        assertThatThrownBy(() -> scanner.scan(mappings, List.of(controller.getClass())))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageStartingWith("Invalid Authvane permission annotations:")
                .hasMessageContaining("Invoice:Delete");
    }

    @Test
    void bothAppPermissionAndAuthenticatedOnlyThrowsException() throws Exception {
        TestFixtures.BothAnnotationsController controller = new TestFixtures.BothAnnotationsController();
        Method conflictMethod = controller.getClass().getMethod("conflict");

        Map<RequestMappingInfo, HandlerMethod> mappings = Map.of(
                mapping("/both-annotations", RequestMethod.GET), new HandlerMethod(controller, conflictMethod)
        );

        assertThatThrownBy(() -> scanner.scan(mappings, List.of(controller.getClass())))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageStartingWith("Invalid Authvane permission annotations:")
                .hasMessageContaining("has both @AppPermission and @AuthenticatedOnly");
    }

    @Test
    void nonHandlerServiceWithAppPermissionThrowsException() {
        Map<RequestMappingInfo, HandlerMethod> mappings = Map.of();
        List<Class<?>> appTypes = List.of(TestFixtures.NonHandlerService.class);

        assertThatThrownBy(() -> scanner.scan(mappings, appTypes))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageStartingWith("Invalid Authvane permission annotations:")
                .hasMessageContaining("@AppPermission on NonHandlerService#someServiceMethod is ignored because the method is not a request handler");
    }

    @Test
    void declaredPermissionsOnServiceAreAddedWithEmptyEndpoints() {
        Map<RequestMappingInfo, HandlerMethod> mappings = Map.of();
        List<Class<?>> appTypes = List.of(TestFixtures.DeclaredService.class);

        PermissionCatalog catalog = scanner.scan(mappings, appTypes);

        assertThat(catalog.permissions()).hasSize(2);
        assertThat(catalog.names()).containsExactly("declared:perm1", "declared:perm2");
        assertThat(catalog.permissions().get(0).endpoints()).isEmpty();
        assertThat(catalog.permissions().get(1).endpoints()).isEmpty();
    }

    @Test
    void unannotatedEndpointAppearsInUnannotatedEndpointsList() throws Exception {
        TestFixtures.UnannotatedController controller = new TestFixtures.UnannotatedController();
        Method infoMethod = controller.getClass().getMethod("info");

        Map<RequestMappingInfo, HandlerMethod> mappings = Map.of(
                mapping("/unannotated/info", RequestMethod.GET), new HandlerMethod(controller, infoMethod)
        );

        PermissionCatalog catalog = scanner.scan(mappings, List.of(controller.getClass()));

        assertThat(catalog.requirements()).isEmpty();
        assertThat(catalog.unannotatedEndpoints()).hasSize(1);
        assertThat(catalog.unannotatedEndpoints().get(0)).contains("GET").contains("/unannotated/info").contains("UnannotatedController#info");
    }

    @Test
    void requestMappingWithoutHttpMethodResultsInWildcardMethod() throws Exception {
        TestFixtures.AnyMethodController controller = new TestFixtures.AnyMethodController();
        Method allMethod = controller.getClass().getMethod("all");

        Map<RequestMappingInfo, HandlerMethod> mappings = Map.of(
                mapping("/any-method/all"), new HandlerMethod(controller, allMethod)
        );

        PermissionCatalog catalog = scanner.scan(mappings, List.of(controller.getClass()));

        assertThat(catalog.permissions()).hasSize(1);
        PermissionDefinition def = catalog.permissions().get(0);
        assertThat(def.endpoints()).containsExactly(new EndpointRef("*", "/any-method/all"));
    }

    @Test
    void checkPermissionCountEnforcesMax1000() {
        List<String> violations1000 = new ArrayList<>();
        PermissionCatalogScanner.checkPermissionCount(1000, violations1000);
        assertThat(violations1000).isEmpty();

        List<String> violations1001 = new ArrayList<>();
        PermissionCatalogScanner.checkPermissionCount(1001, violations1001);
        assertThat(violations1001).hasSize(1);
        assertThat(violations1001.get(0)).contains("The catalog has 1001 permissions; Authvane accepts at most 1000");
    }

    @Test
    void multipleViolationsAreAllIncludedInExceptionMessage() throws Exception {
        TestFixtures.ConflictGroupController conflictController = new TestFixtures.ConflictGroupController();
        Method epA = conflictController.getClass().getMethod("epA");
        Method epB = conflictController.getClass().getMethod("epB");

        TestFixtures.InvalidNameController invalidController = new TestFixtures.InvalidNameController();
        Method badMethod = invalidController.getClass().getMethod("badName");

        Map<RequestMappingInfo, HandlerMethod> mappings = new HashMap<>();
        mappings.put(mapping("/conflict-group/a", RequestMethod.GET), new HandlerMethod(conflictController, epA));
        mappings.put(mapping("/conflict-group/b", RequestMethod.GET), new HandlerMethod(conflictController, epB));
        mappings.put(mapping("/invalid-name", RequestMethod.GET), new HandlerMethod(invalidController, badMethod));

        assertThatThrownBy(() -> scanner.scan(mappings, List.of(conflictController.getClass(), invalidController.getClass())))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Permission 'conflict:perm' is declared with different groups")
                .hasMessageContaining("Invoice:Delete");
    }
}
