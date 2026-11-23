package com.company.uaa.connector.integration.disabled;

import static org.assertj.core.api.Assertions.assertThat;

import com.company.uaa.connector.config.UaaConnectorAutoConfiguration;
import com.company.uaa.connector.config.UaaConnectorProperties;
import com.company.uaa.connector.security.UaaSecurityConfigurer;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;

class DisabledConnectorTest {

    private final WebApplicationContextRunner runner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(UaaConnectorAutoConfiguration.class));

    @Test
    void whenConnectorDisabledBeansAreNotLoaded() {
        runner.withPropertyValues("uaa.connector.enabled=false")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(UaaConnectorProperties.class);
                    assertThat(context).doesNotHaveBean(UaaSecurityConfigurer.class);
                });
    }
}
