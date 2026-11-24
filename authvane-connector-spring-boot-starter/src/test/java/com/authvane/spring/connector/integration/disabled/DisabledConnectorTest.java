package com.authvane.spring.connector.integration.disabled;

import static org.assertj.core.api.Assertions.assertThat;

import com.authvane.spring.connector.config.AuthvaneConnectorAutoConfiguration;
import com.authvane.spring.connector.config.AuthvaneConnectorProperties;
import com.authvane.spring.connector.security.AuthvaneSecurityConfigurer;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;

class DisabledConnectorTest {

    private final WebApplicationContextRunner runner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(AuthvaneConnectorAutoConfiguration.class));

    @Test
    void whenConnectorDisabledBeansAreNotLoaded() {
        runner.withPropertyValues("authvane.connector.enabled=false")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(AuthvaneConnectorProperties.class);
                    assertThat(context).doesNotHaveBean(AuthvaneSecurityConfigurer.class);
                });
    }
}
