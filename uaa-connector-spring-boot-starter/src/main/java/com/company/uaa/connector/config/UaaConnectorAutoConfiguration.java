package com.company.uaa.connector.config;

import com.company.uaa.connector.catalog.PermissionCatalogHolder;
import com.company.uaa.connector.catalog.PermissionCatalogScanner;
import com.company.uaa.connector.client.UaaServiceClient;
import com.company.uaa.connector.permission.CachingPermissionResolver;
import com.company.uaa.connector.permission.PermissionResolver;
import com.company.uaa.connector.permission.UaaPermissions;
import com.company.uaa.connector.security.AppPermissionAuthorizationManager;
import com.company.uaa.connector.security.UaaEnforcementGuard;
import com.company.uaa.connector.security.UaaJwtDecoderFactory;
import com.company.uaa.connector.security.UaaSecurityConfigurer;
import com.company.uaa.connector.sync.PermissionSyncRunner;
import java.net.http.HttpClient;
import java.time.Clock;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

@AutoConfiguration(
        beforeName = {
            "org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration",
            "org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration",
            "org.springframework.boot.security.oauth2.server.resource.autoconfigure.OAuth2ResourceServerAutoConfiguration"
        })
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnProperty(prefix = "uaa.connector", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(UaaConnectorProperties.class)
public class UaaConnectorAutoConfiguration {

    public static ClientHttpRequestFactory uaaRequestFactory(UaaConnectorProperties properties) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(properties.http().connectTimeout())
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(properties.http().readTimeout());
        return factory;
    }

    @Bean
    @ConditionalOnMissingBean
    UaaServiceClient uaaServiceClient(UaaConnectorProperties properties) {
        return new UaaServiceClient(properties, uaaRequestFactory(properties));
    }

    @Bean
    @ConditionalOnMissingBean
    PermissionCatalogScanner uaaPermissionCatalogScanner(UaaConnectorProperties properties) {
        return new PermissionCatalogScanner(properties.permissionSync().defaultGroup());
    }

    @Bean
    PermissionCatalogHolder uaaPermissionCatalogHolder(
            ConfigurableListableBeanFactory beanFactory, PermissionCatalogScanner scanner) {
        return new PermissionCatalogHolder(beanFactory, scanner);
    }

    @Bean
    @ConditionalOnProperty(prefix = "uaa.connector.permission-sync", name = "enabled", havingValue = "true", matchIfMissing = true)
    PermissionSyncRunner uaaPermissionSyncRunner(
            PermissionCatalogHolder catalogHolder, UaaServiceClient client, UaaConnectorProperties properties) {
        return new PermissionSyncRunner(catalogHolder, client, properties.permissionSync());
    }

    @Bean
    JwtDecoder uaaJwtDecoder(UaaConnectorProperties properties) {
        return UaaJwtDecoderFactory.create(properties, new RestTemplate(uaaRequestFactory(properties)));
    }

    @Bean
    @ConditionalOnMissingBean
    PermissionResolver uaaPermissionResolver(UaaServiceClient client, UaaConnectorProperties properties) {
        return new CachingPermissionResolver(client, properties.permissionCache(), Clock.systemUTC());
    }

    @Bean
    @ConditionalOnMissingBean
    UaaPermissions uaaPermissions(PermissionResolver resolver, PermissionCatalogHolder catalogHolder) {
        return new UaaPermissions(resolver, catalogHolder);
    }

    @Bean
    AppPermissionAuthorizationManager uaaAppPermissionAuthorizationManager(
            @Qualifier("requestMappingHandlerMapping") ObjectProvider<RequestMappingHandlerMapping> handlerMapping,
            PermissionCatalogHolder catalogHolder,
            PermissionResolver permissionResolver) {
        return new AppPermissionAuthorizationManager(handlerMapping, catalogHolder, permissionResolver);
    }

    @Bean
    UaaSecurityConfigurer uaaSecurityConfigurer(
            @Qualifier("uaaJwtDecoder") JwtDecoder jwtDecoder,
            AppPermissionAuthorizationManager authorizationManager,
            UaaConnectorProperties properties) {
        return new UaaSecurityConfigurer(jwtDecoder, authorizationManager, properties.security().publicPaths());
    }

    @Bean
    @ConditionalOnMissingBean(SecurityFilterChain.class)
    @ConditionalOnProperty(prefix = "uaa.connector.security", name = "default-filter-chain", havingValue = "true", matchIfMissing = true)
    SecurityFilterChain uaaSecurityFilterChain(HttpSecurity http, UaaSecurityConfigurer configurer) throws Exception {
        return configurer.apply(http).build();
    }

    @Bean
    UaaEnforcementGuard uaaEnforcementGuard(PermissionCatalogHolder catalogHolder, UaaSecurityConfigurer configurer) {
        return new UaaEnforcementGuard(catalogHolder, configurer);
    }
}
