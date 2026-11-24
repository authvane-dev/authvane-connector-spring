package com.authvane.spring.connector.config;

import com.authvane.spring.connector.catalog.PermissionCatalogHolder;
import com.authvane.spring.connector.catalog.PermissionCatalogScanner;
import com.authvane.spring.connector.client.AuthvaneServiceClient;
import com.authvane.spring.connector.permission.CachingPermissionResolver;
import com.authvane.spring.connector.permission.PermissionResolver;
import com.authvane.spring.connector.permission.AuthvanePermissions;
import com.authvane.spring.connector.security.AppPermissionAuthorizationManager;
import com.authvane.spring.connector.security.AuthvaneEnforcementGuard;
import com.authvane.spring.connector.security.AuthvaneJwtDecoderFactory;
import com.authvane.spring.connector.security.AuthvaneSecurityConfigurer;
import com.authvane.spring.connector.sync.PermissionSyncRunner;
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
@ConditionalOnProperty(prefix = "authvane.connector", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(AuthvaneConnectorProperties.class)
public class AuthvaneConnectorAutoConfiguration {

    public static ClientHttpRequestFactory authvaneRequestFactory(AuthvaneConnectorProperties properties) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(properties.http().connectTimeout())
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(properties.http().readTimeout());
        return factory;
    }

    @Bean
    @ConditionalOnMissingBean
    AuthvaneServiceClient authvaneServiceClient(AuthvaneConnectorProperties properties) {
        return new AuthvaneServiceClient(properties, authvaneRequestFactory(properties));
    }

    @Bean
    @ConditionalOnMissingBean
    PermissionCatalogScanner authvanePermissionCatalogScanner(AuthvaneConnectorProperties properties) {
        return new PermissionCatalogScanner(properties.permissionSync().defaultGroup());
    }

    @Bean
    PermissionCatalogHolder authvanePermissionCatalogHolder(
            ConfigurableListableBeanFactory beanFactory, PermissionCatalogScanner scanner) {
        return new PermissionCatalogHolder(beanFactory, scanner);
    }

    @Bean
    @ConditionalOnProperty(prefix = "authvane.connector.permission-sync", name = "enabled", havingValue = "true", matchIfMissing = true)
    PermissionSyncRunner authvanePermissionSyncRunner(
            PermissionCatalogHolder catalogHolder, AuthvaneServiceClient client, AuthvaneConnectorProperties properties) {
        return new PermissionSyncRunner(catalogHolder, client, properties.permissionSync());
    }

    @Bean
    JwtDecoder authvaneJwtDecoder(AuthvaneConnectorProperties properties) {
        return AuthvaneJwtDecoderFactory.create(properties, new RestTemplate(authvaneRequestFactory(properties)));
    }

    @Bean
    @ConditionalOnMissingBean
    PermissionResolver authvanePermissionResolver(AuthvaneServiceClient client, AuthvaneConnectorProperties properties) {
        return new CachingPermissionResolver(client, properties.permissionCache(), Clock.systemUTC());
    }

    @Bean
    @ConditionalOnMissingBean
    AuthvanePermissions authvanePermissions(PermissionResolver resolver, PermissionCatalogHolder catalogHolder) {
        return new AuthvanePermissions(resolver, catalogHolder);
    }

    @Bean
    AppPermissionAuthorizationManager authvaneAppPermissionAuthorizationManager(
            @Qualifier("requestMappingHandlerMapping") ObjectProvider<RequestMappingHandlerMapping> handlerMapping,
            PermissionCatalogHolder catalogHolder,
            PermissionResolver permissionResolver) {
        return new AppPermissionAuthorizationManager(handlerMapping, catalogHolder, permissionResolver);
    }

    @Bean
    AuthvaneSecurityConfigurer authvaneSecurityConfigurer(
            @Qualifier("authvaneJwtDecoder") JwtDecoder jwtDecoder,
            AppPermissionAuthorizationManager authorizationManager,
            AuthvaneConnectorProperties properties) {
        return new AuthvaneSecurityConfigurer(jwtDecoder, authorizationManager, properties.security().publicPaths());
    }

    @Bean
    @ConditionalOnMissingBean(SecurityFilterChain.class)
    @ConditionalOnProperty(prefix = "authvane.connector.security", name = "default-filter-chain", havingValue = "true", matchIfMissing = true)
    SecurityFilterChain authvaneSecurityFilterChain(HttpSecurity http, AuthvaneSecurityConfigurer configurer) throws Exception {
        return configurer.apply(http).build();
    }

    @Bean
    AuthvaneEnforcementGuard authvaneEnforcementGuard(PermissionCatalogHolder catalogHolder, AuthvaneSecurityConfigurer configurer) {
        return new AuthvaneEnforcementGuard(catalogHolder, configurer);
    }
}
