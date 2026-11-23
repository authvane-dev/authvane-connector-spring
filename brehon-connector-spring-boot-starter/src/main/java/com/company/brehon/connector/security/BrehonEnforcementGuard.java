package com.company.brehon.connector.security;

import com.company.brehon.connector.catalog.PermissionCatalogHolder;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.context.ApplicationListener;
import org.springframework.context.event.ContextRefreshedEvent;

public class BrehonEnforcementGuard implements ApplicationListener<ContextRefreshedEvent>, ApplicationContextAware {

    private final PermissionCatalogHolder catalogHolder;
    private final BrehonSecurityConfigurer configurer;
    private ApplicationContext applicationContext;

    public BrehonEnforcementGuard(PermissionCatalogHolder catalogHolder, BrehonSecurityConfigurer configurer) {
        this.catalogHolder = catalogHolder;
        this.configurer = configurer;
    }

    @Override
    public void setApplicationContext(ApplicationContext applicationContext) {
        this.applicationContext = applicationContext;
    }

    @Override
    public void onApplicationEvent(ContextRefreshedEvent event) {
        if (event.getApplicationContext() != this.applicationContext) {
            return;
        }
        if (!catalogHolder.catalog().requirements().isEmpty() && !configurer.isApplied()) {
            throw new IllegalStateException(
                    "Endpoints are annotated with @AppPermission but no SecurityFilterChain applies BrehonSecurityConfigurer. "
                            + "Call BrehonSecurityConfigurer.apply(http) in your SecurityFilterChain bean.");
        }
    }
}
