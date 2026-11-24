package com.authvane.spring.connector.catalog;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.boot.autoconfigure.AutoConfigurationPackages;
import org.springframework.util.ClassUtils;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** Scans the application once all singletons exist and exposes the resulting permission catalog. */
public class PermissionCatalogHolder implements SmartInitializingSingleton {

    static final String HANDLER_MAPPING_BEAN_NAME = "requestMappingHandlerMapping";

    private final ConfigurableListableBeanFactory beanFactory;
    private final PermissionCatalogScanner scanner;
    private volatile PermissionCatalog catalog;

    public PermissionCatalogHolder(ConfigurableListableBeanFactory beanFactory, PermissionCatalogScanner scanner) {
        this.beanFactory = beanFactory;
        this.scanner = scanner;
    }

    @Override
    public void afterSingletonsInstantiated() {
        Map<RequestMappingInfo, HandlerMethod> handlerMethods = Map.of();
        if (beanFactory.containsBean(HANDLER_MAPPING_BEAN_NAME)) {
            handlerMethods = beanFactory
                    .getBean(HANDLER_MAPPING_BEAN_NAME, RequestMappingHandlerMapping.class)
                    .getHandlerMethods();
        }
        this.catalog = scanner.scan(handlerMethods, applicationTypes());
    }

    public PermissionCatalog catalog() {
        PermissionCatalog current = catalog;
        if (current == null) {
            throw new IllegalStateException("The Authvane permission catalog is not initialized yet");
        }
        return current;
    }

    private List<Class<?>> applicationTypes() {
        if (!AutoConfigurationPackages.has(beanFactory)) {
            return List.of();
        }
        List<String> packages = AutoConfigurationPackages.get(beanFactory);
        Set<Class<?>> types = new LinkedHashSet<>();
        for (String beanName : beanFactory.getBeanDefinitionNames()) {
            Class<?> type = beanFactory.getType(beanName, false);
            if (type == null) {
                continue;
            }
            Class<?> userType = ClassUtils.getUserClass(type);
            String packageName = userType.getPackageName();
            boolean inApplication = packages.stream()
                    .anyMatch(base -> packageName.equals(base) || packageName.startsWith(base + "."));
            if (inApplication) {
                types.add(userType);
            }
        }
        return List.copyOf(types);
    }
}
