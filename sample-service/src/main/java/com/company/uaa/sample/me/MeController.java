package com.company.uaa.sample.me;

import com.company.uaa.connector.annotation.AuthenticatedOnly;
import com.company.uaa.connector.security.UaaPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class MeController {

    @GetMapping("/me")
    @AuthenticatedOnly
    public UaaPrincipal me(@AuthenticationPrincipal UaaPrincipal principal) {
        return principal;
    }
}
