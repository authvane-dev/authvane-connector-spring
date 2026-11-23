package com.company.brehon.connector.integration.disabled;

import static org.assertj.core.api.Assertions.assertThat;

import com.company.brehon.connector.config.BrehonConnectorAutoConfiguration;
import com.company.brehon.connector.config.BrehonConnectorProperties;
import com.company.brehon.connector.security.BrehonSecurityConfigurer;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;

class DisabledConnectorTest {

    private final WebApplicationContextRunner runner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(BrehonConnectorAutoConfiguration.class));

    @Test
    void whenConnectorDisabledBeansAreNotLoaded() {
        runner.withPropertyValues("brehon.connector.enabled=false")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(BrehonConnectorProperties.class);
                    assertThat(context).doesNotHaveBean(BrehonSecurityConfigurer.class);
                });
    }
}
