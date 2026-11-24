package com.authvane.spring.connector.catalog;

import com.authvane.spring.connector.annotation.AppPermission;
import com.authvane.spring.connector.annotation.AuthenticatedOnly;
import com.authvane.spring.connector.annotation.DeclaredPermission;
import com.authvane.spring.connector.annotation.PermissionGroup;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.util.ClassUtils;
import org.springframework.util.ReflectionUtils;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;

public final class PermissionCatalogScanner {

    private static final Logger log = LoggerFactory.getLogger(PermissionCatalogScanner.class);

    private final String defaultGroup;

    public PermissionCatalogScanner(String defaultGroup) {
        this.defaultGroup = defaultGroup;
    }

    private static class IntermediateDefinition {
        final String name;
        final Set<String> groups = new LinkedHashSet<>();
        final Set<String> descriptions = new LinkedHashSet<>();
        final Set<EndpointRef> endpoints = new TreeSet<>();

        IntermediateDefinition(String name) {
            this.name = name;
        }
    }

    /**
     * @param handlerMethods every request mapping of the application, as returned by
     *     {@code RequestMappingHandlerMapping.getHandlerMethods()}
     * @param applicationTypes user classes of the beans that live in the application's own packages
     * @throws IllegalStateException listing every violation when the annotations are inconsistent
     */
    public PermissionCatalog scan(
            Map<RequestMappingInfo, HandlerMethod> handlerMethods, Collection<Class<?>> applicationTypes) {

        List<String> violations = new ArrayList<>();
        Map<Method, String> requirements = new HashMap<>();
        List<String> unannotatedEndpoints = new ArrayList<>();
        Map<String, IntermediateDefinition> intermediateMap = new LinkedHashMap<>();
        Set<Method> discoveredHandlerMethods = new HashSet<>();
        Set<Class<?>> discoveredHandlerClasses = new HashSet<>();

        // 1. Handler methods
        for (Map.Entry<RequestMappingInfo, HandlerMethod> entry : handlerMethods.entrySet()) {
            RequestMappingInfo info = entry.getKey();
            HandlerMethod handler = entry.getValue();

            Class<?> beanType = ClassUtils.getUserClass(handler.getBeanType());
            Method method = handler.getMethod();
            discoveredHandlerMethods.add(method);
            discoveredHandlerClasses.add(beanType);

            AppPermission methodAppPerm = AnnotatedElementUtils.findMergedAnnotation(method, AppPermission.class);
            AuthenticatedOnly methodAuthOnly = AnnotatedElementUtils.findMergedAnnotation(method, AuthenticatedOnly.class);

            AppPermission classAppPerm = AnnotatedElementUtils.findMergedAnnotation(beanType, AppPermission.class);
            AuthenticatedOnly classAuthOnly = AnnotatedElementUtils.findMergedAnnotation(beanType, AuthenticatedOnly.class);
            PermissionGroup classGroup = AnnotatedElementUtils.findMergedAnnotation(beanType, PermissionGroup.class);

            if (methodAppPerm != null && methodAuthOnly != null) {
                violations.add(beanType.getSimpleName() + "#" + method.getName() + " has both @AppPermission and @AuthenticatedOnly");
            }
            if (classAppPerm != null && classAuthOnly != null) {
                violations.add(beanType.getSimpleName() + " has both @AppPermission and @AuthenticatedOnly");
            }

            // Determine effective permission
            AppPermission effectivePerm = null;
            if (methodAppPerm != null) {
                effectivePerm = methodAppPerm;
            } else if (methodAuthOnly != null) {
                effectivePerm = null;
            } else if (classAppPerm != null) {
                effectivePerm = classAppPerm;
            }

            if (effectivePerm != null) {
                String group = effectivePerm.group();
                if (group == null || group.isEmpty()) {
                    if (classGroup != null && !classGroup.value().isEmpty()) {
                        group = classGroup.value();
                    } else {
                        group = defaultGroup;
                    }
                }

                String description = effectivePerm.description();
                if (description != null && description.isEmpty()) {
                    description = null;
                }

                List<EndpointRef> refs = new ArrayList<>();
                Set<String> patterns = info.getPatternValues();
                Set<RequestMethod> methods = info.getMethodsCondition().getMethods();

                for (String pattern : patterns) {
                    if (methods.isEmpty()) {
                        refs.add(new EndpointRef("*", pattern));
                    } else {
                        for (RequestMethod reqMethod : methods) {
                            refs.add(new EndpointRef(reqMethod.name(), pattern));
                        }
                    }
                }

                requirements.put(method, effectivePerm.value());

                IntermediateDefinition def = intermediateMap.computeIfAbsent(
                        effectivePerm.value(), IntermediateDefinition::new);
                if (group != null && !group.isEmpty()) {
                    def.groups.add(group);
                }
                if (description != null) {
                    def.descriptions.add(description);
                }
                def.endpoints.addAll(refs);
            } else {
                boolean isExcluded = methodAuthOnly != null || classAuthOnly != null;
                if (!isExcluded && !beanType.getPackageName().startsWith("org.springframework.")) {
                    Set<RequestMethod> methods = info.getMethodsCondition().getMethods();
                    String methodStr;
                    if (methods.isEmpty()) {
                        methodStr = "*";
                    } else {
                        methodStr = methods.stream().map(Enum::name).sorted().toList().toString();
                    }
                    String patterns = info.getPatternValues().toString();
                    unannotatedEndpoints.add(methodStr + " " + patterns + " (" + beanType.getSimpleName() + "#" + method.getName() + ")");
                }
            }
        }

        // 2. Application types
        for (Class<?> type : applicationTypes) {
            Set<DeclaredPermission> declared = AnnotatedElementUtils.findMergedRepeatableAnnotations(
                    type, DeclaredPermission.class);
            for (DeclaredPermission dp : declared) {
                String group = dp.group();
                if (group == null || group.isEmpty()) {
                    group = defaultGroup;
                }
                String description = dp.description();
                if (description != null && description.isEmpty()) {
                    description = null;
                }
                IntermediateDefinition def = intermediateMap.computeIfAbsent(dp.name(), IntermediateDefinition::new);
                if (group != null && !group.isEmpty()) {
                    def.groups.add(group);
                }
                if (description != null) {
                    def.descriptions.add(description);
                }
            }

            for (Method m : ReflectionUtils.getUniqueDeclaredMethods(type)) {
                if (AnnotatedElementUtils.findMergedAnnotation(m, AppPermission.class) != null) {
                    if (!discoveredHandlerMethods.contains(m)) {
                        violations.add("@AppPermission on " + type.getSimpleName() + "#" + m.getName()
                                + " is ignored because the method is not a request handler");
                    }
                }
            }

            if (AnnotatedElementUtils.findMergedAnnotation(type, AppPermission.class) != null) {
                if (!discoveredHandlerClasses.contains(type)) {
                    violations.add("@AppPermission on " + type.getSimpleName()
                            + " is ignored because the class has no request handlers");
                }
            }
        }

        // 3. Merging
        List<PermissionDefinition> resultPermissions = new ArrayList<>();
        for (IntermediateDefinition def : intermediateMap.values()) {
            if (def.groups.size() > 1) {
                violations.add("Permission '" + def.name + "' is declared with different groups: " + String.join(", ", def.groups));
            }
            if (def.descriptions.size() > 1) {
                violations.add("Permission '" + def.name + "' is declared with different descriptions");
            }

            String group = def.groups.isEmpty() ? defaultGroup : def.groups.iterator().next();
            String description = def.descriptions.isEmpty() ? null : def.descriptions.iterator().next();
            List<EndpointRef> endpoints = new ArrayList<>(def.endpoints);

            PermissionDefinition definition = new PermissionDefinition(def.name, group, description, endpoints);
            resultPermissions.add(definition);
        }

        // 4. Validation
        for (PermissionDefinition def : resultPermissions) {
            violations.addAll(PermissionNameRules.violations(def));
        }
        checkPermissionCount(resultPermissions.size(), violations);

        if (!violations.isEmpty()) {
            String message = "Invalid Authvane permission annotations:\n" + String.join("\n", violations);
            throw new IllegalStateException(message);
        }

        // 5. Warnings
        for (String unannotated : unannotatedEndpoints) {
            log.warn("Endpoint {} has no @AppPermission and only requires a valid access token", unannotated);
        }

        // 6. Result
        resultPermissions.sort(Comparator.comparing(PermissionDefinition::name));
        return new PermissionCatalog(resultPermissions, requirements, unannotatedEndpoints);
    }

    static void checkPermissionCount(int count, List<String> violations) {
        if (count > PermissionNameRules.MAX_PERMISSIONS) {
            violations.add("The catalog has " + count + " permissions; Authvane accepts at most " + PermissionNameRules.MAX_PERMISSIONS);
        }
    }
}
