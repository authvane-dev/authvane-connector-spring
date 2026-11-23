package com.company.brehon.connector.config;

import com.company.brehon.connector.catalog.PermissionCatalogHolder;
import com.company.brehon.connector.catalog.PermissionCatalogScanner;
import com.company.brehon.connector.client.BrehonServiceClient;
import com.company.brehon.connector.permission.CachingPermissionResolver;
import com.company.brehon.connector.permission.PermissionResolver;
import com.company.brehon.connector.permission.BrehonPermissions;
import com.company.brehon.connector.security.AppPermissionAuthorizationManager;
import com.company.brehon.connector.security.BrehonEnforcementGuard;
import com.company.brehon.connector.security.BrehonJwtDecoderFactory;
import com.company.brehon.connector.security.BrehonSecurityConfigurer;
import com.company.brehon.connector.sync.PermissionSyncRunner;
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
@ConditionalOnProperty(prefix = "brehon.connector", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(BrehonConnectorProperties.class)
public class BrehonConnectorAutoConfiguration {

    public static ClientHttpRequestFactory brehonRequestFactory(BrehonConnectorProperties properties) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(properties.http().connectTimeout())
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(properties.http().readTimeout());
        return factory;
    }

    @Bean
    @ConditionalOnMissingBean
    BrehonServiceClient brehonServiceClient(BrehonConnectorProperties properties) {
        return new BrehonServiceClient(properties, brehonRequestFactory(properties));
    }

    @Bean
    @ConditionalOnMissingBean
    PermissionCatalogScanner brehonPermissionCatalogScanner(BrehonConnectorProperties properties) {
        return new PermissionCatalogScanner(properties.permissionSync().defaultGroup());
    }

    @Bean
    PermissionCatalogHolder brehonPermissionCatalogHolder(
            ConfigurableListableBeanFactory beanFactory, PermissionCatalogScanner scanner) {
        return new PermissionCatalogHolder(beanFactory, scanner);
    }

    @Bean
    @ConditionalOnProperty(prefix = "brehon.connector.permission-sync", name = "enabled", havingValue = "true", matchIfMissing = true)
    PermissionSyncRunner brehonPermissionSyncRunner(
            PermissionCatalogHolder catalogHolder, BrehonServiceClient client, BrehonConnectorProperties properties) {
        return new PermissionSyncRunner(catalogHolder, client, properties.permissionSync());
    }

    @Bean
    JwtDecoder brehonJwtDecoder(BrehonConnectorProperties properties) {
        return BrehonJwtDecoderFactory.create(properties, new RestTemplate(brehonRequestFactory(properties)));
    }

    @Bean
    @ConditionalOnMissingBean
    PermissionResolver brehonPermissionResolver(BrehonServiceClient client, BrehonConnectorProperties properties) {
        return new CachingPermissionResolver(client, properties.permissionCache(), Clock.systemUTC());
    }

    @Bean
    @ConditionalOnMissingBean
    BrehonPermissions brehonPermissions(PermissionResolver resolver, PermissionCatalogHolder catalogHolder) {
        return new BrehonPermissions(resolver, catalogHolder);
    }

    @Bean
    AppPermissionAuthorizationManager brehonAppPermissionAuthorizationManager(
            @Qualifier("requestMappingHandlerMapping") ObjectProvider<RequestMappingHandlerMapping> handlerMapping,
            PermissionCatalogHolder catalogHolder,
            PermissionResolver permissionResolver) {
        return new AppPermissionAuthorizationManager(handlerMapping, catalogHolder, permissionResolver);
    }

    @Bean
    BrehonSecurityConfigurer brehonSecurityConfigurer(
            @Qualifier("brehonJwtDecoder") JwtDecoder jwtDecoder,
            AppPermissionAuthorizationManager authorizationManager,
            BrehonConnectorProperties properties) {
        return new BrehonSecurityConfigurer(jwtDecoder, authorizationManager, properties.security().publicPaths());
    }

    @Bean
    @ConditionalOnMissingBean(SecurityFilterChain.class)
    @ConditionalOnProperty(prefix = "brehon.connector.security", name = "default-filter-chain", havingValue = "true", matchIfMissing = true)
    SecurityFilterChain brehonSecurityFilterChain(HttpSecurity http, BrehonSecurityConfigurer configurer) throws Exception {
        return configurer.apply(http).build();
    }

    @Bean
    BrehonEnforcementGuard brehonEnforcementGuard(PermissionCatalogHolder catalogHolder, BrehonSecurityConfigurer configurer) {
        return new BrehonEnforcementGuard(catalogHolder, configurer);
    }
}
