package com.policypulse.billing.security;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import org.springframework.security.oauth2.jwt.Jwt;
import java.time.Instant;
import java.util.*;
class JwtPolicyTest {
    @Test void missingExpiryFailsValidationAndUntrustedRolesNeverEscalate() {
        var token=Jwt.withTokenValue("test").header("alg","RS256").issuer("https://issuer.test").subject("user")
                .audience(List.of("aud")).claim("realm_access",Map.of("roles",List.of("ADMIN"))).build();
        assertTrue(JwtPolicy.validator("https://issuer.test","aud").validate(token).hasErrors());
        assertTrue(new JwtPolicy().convert(token).getAuthorities().isEmpty());
    }
    @Test void serviceAccountsCannotUseStaffRoles() {
        var token=Jwt.withTokenValue("test").header("alg","RS256").subject("machine").expiresAt(Instant.now().plusSeconds(300))
                .claim("azp","policy-pulse-customer").claim("realm_access",Map.of("roles",List.of("ADMIN","SERVICE_POLICY_READ"))).build();
        assertEquals(List.of("ROLE_SERVICE_POLICY_READ"),new JwtPolicy().convert(token).getAuthorities().stream().map(Object::toString).toList());
    }
}
