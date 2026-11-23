package com.company.brehon.sample.me;

import com.company.brehon.connector.annotation.AuthenticatedOnly;
import com.company.brehon.connector.security.BrehonPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class MeController {

    @GetMapping("/me")
    @AuthenticatedOnly
    public BrehonPrincipal me(@AuthenticationPrincipal BrehonPrincipal principal) {
        return principal;
    }
}
