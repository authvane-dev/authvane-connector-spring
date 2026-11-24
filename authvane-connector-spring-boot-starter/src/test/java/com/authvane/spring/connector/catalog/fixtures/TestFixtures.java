package com.authvane.spring.connector.catalog.fixtures;

import com.authvane.spring.connector.annotation.AppPermission;
import com.authvane.spring.connector.annotation.AuthenticatedOnly;
import com.authvane.spring.connector.annotation.DeclaredPermission;
import com.authvane.spring.connector.annotation.PermissionGroup;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

public class TestFixtures {

    @RestController
    @RequestMapping("/invoices")
    public static class SingleMethodController {
        @DeleteMapping("/{id}")
        @AppPermission(value = "invoice:delete", group = "Invoices", description = "Delete invoice")
        public void deleteInvoice() {}
    }

    @RestController
    @RequestMapping("/orders")
    @AppPermission(value = "order:manage", group = "Orders")
    public static class ClassLevelController {
        @GetMapping
        public void listOrders() {}

        @GetMapping("/{id}")
        @AppPermission(value = "order:view", group = "Orders")
        public void viewOrder() {}

        @GetMapping("/ping")
        @AuthenticatedOnly
        public void ping() {}
    }

    @RestController
    @RequestMapping("/group-test")
    @PermissionGroup("CustomGroup")
    public static class GroupHierarchyController {
        @GetMapping("/1")
        @AppPermission(value = "perm:one", group = "ExplicitGroup")
        public void m1() {}

        @GetMapping("/2")
        @AppPermission(value = "perm:two")
        public void m2() {}

        @GetMapping("/3")
        @AppPermission(value = "perm:three")
        public void m3() {}
    }

    @RestController
    @RequestMapping("/shared")
    public static class SharedPermissionController {
        @GetMapping("/endpoint1")
        @AppPermission(value = "shared:perm", group = "Shared", description = "Shared Desc")
        public void ep1() {}

        @GetMapping("/endpoint2")
        @AppPermission(value = "shared:perm", group = "Shared")
        public void ep2() {}
    }

    @RestController
    @RequestMapping("/conflict-group")
    public static class ConflictGroupController {
        @GetMapping("/a")
        @AppPermission(value = "conflict:perm", group = "GroupA")
        public void epA() {}

        @GetMapping("/b")
        @AppPermission(value = "conflict:perm", group = "GroupB")
        public void epB() {}
    }

    @RestController
    @RequestMapping("/invalid-name")
    public static class InvalidNameController {
        @GetMapping
        @AppPermission("Invoice:Delete")
        public void badName() {}
    }

    @RestController
    @RequestMapping("/both-annotations")
    public static class BothAnnotationsController {
        @GetMapping
        @AppPermission("some:perm")
        @AuthenticatedOnly
        public void conflict() {}
    }

    public static class NonHandlerService {
        @AppPermission("ignored:perm")
        public void someServiceMethod() {}
    }

    @DeclaredPermission(name = "declared:perm1", group = "DecGroup")
    @DeclaredPermission(name = "declared:perm2", group = "DecGroup")
    public static class DeclaredService {
    }

    @RestController
    @RequestMapping("/unannotated")
    public static class UnannotatedController {
        @GetMapping("/info")
        public void info() {}
    }

    @RestController
    @RequestMapping("/any-method")
    public static class AnyMethodController {
        @RequestMapping("/all")
        @AppPermission("any:method")
        public void all() {}
    }
}
