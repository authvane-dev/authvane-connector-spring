package com.brehon.spring.connector.integration.customchain;

import com.brehon.spring.connector.annotation.AppPermission;
import com.brehon.spring.connector.security.BrehonSecurityConfigurer;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@SpringBootApplication
@RestController
public class CustomChainTestApplication {

    @Bean
    SecurityFilterChain customSecurityFilterChain(HttpSecurity http, BrehonSecurityConfigurer brehon) throws Exception {
        return brehon.apply(http, rules -> rules.requestMatchers("/custom-public").permitAll()).build();
    }

    @GetMapping("/custom-public")
    public String customPublic() {
        return "public-ok";
    }

    @GetMapping("/secured")
    @AppPermission("report:read")
    public String secured() {
        return "secured-ok";
    }
}
