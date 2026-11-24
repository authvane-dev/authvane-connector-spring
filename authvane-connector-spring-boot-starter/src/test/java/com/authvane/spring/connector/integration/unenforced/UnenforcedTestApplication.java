package com.authvane.spring.connector.integration.unenforced;

import com.authvane.spring.connector.annotation.AppPermission;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@SpringBootApplication
@RestController
public class UnenforcedTestApplication {

    @Bean
    SecurityFilterChain badFilterChain(HttpSecurity http) throws Exception {
        return http.authorizeHttpRequests(rules -> rules.anyRequest().permitAll()).build();
    }

    @GetMapping("/guarded")
    @AppPermission("some:perm")
    public String guarded() {
        return "guarded";
    }
}
