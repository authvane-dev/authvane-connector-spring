package com.authvane.spring.connector.security;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

public class AuthvaneClaimsValidator implements OAuth2TokenValidator<Jwt> {

    @Override
    public OAuth2TokenValidatorResult validate(Jwt token) {
        List<OAuth2Error> errors = new ArrayList<>();

        validateUuidClaim(token, "sub", errors);
        validateUuidClaim(token, "app_id", errors);
        validateUuidClaim(token, "tenant_id", errors);

        String clientId = token.getClaimAsString("client_id");
        if (clientId == null || clientId.isBlank()) {
            errors.add(new OAuth2Error("invalid_token", "Claim client_id is missing or invalid", null));
        }

        List<String> roleIds = token.getClaimAsStringList("role_ids");
        if (roleIds == null) {
            errors.add(new OAuth2Error("invalid_token", "Claim role_ids is missing or invalid", null));
        } else {
            for (String roleId : roleIds) {
                try {
                    UUID.fromString(roleId);
                } catch (Exception e) {
                    errors.add(new OAuth2Error("invalid_token", "Claim role_ids is missing or invalid", null));
                    break;
                }
            }
        }

        if (errors.isEmpty()) {
            return OAuth2TokenValidatorResult.success();
        }
        return OAuth2TokenValidatorResult.failure(errors.toArray(new OAuth2Error[0]));
    }

    private void validateUuidClaim(Jwt token, String claimName, List<OAuth2Error> errors) {
        Object val = token.getClaims().get(claimName);
        if (val == null) {
            errors.add(new OAuth2Error("invalid_token", "Claim " + claimName + " is missing or invalid", null));
            return;
        }
        try {
            UUID.fromString(val.toString());
        } catch (Exception e) {
            errors.add(new OAuth2Error("invalid_token", "Claim " + claimName + " is missing or invalid", null));
        }
    }
}
