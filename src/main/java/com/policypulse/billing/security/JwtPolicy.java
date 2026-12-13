package com.policypulse.billing.security;

import java.util.*;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/** Accept only application roles issued by the configured realm to an expected client. */
public final class JwtPolicy implements Converter<Jwt, AbstractAuthenticationToken> {
    private static final Set<String> STAFF = Set.of("ADMIN", "POLICY_MANAGER", "BILLING_MANAGER", "SUPPORT", "READ_ONLY");
    private static final Map<String, String> MACHINES = Map.of(
            "policy-pulse-customer", "SERVICE_POLICY_READ",
            "policy-pulse-notification", "SERVICE_CUSTOMER_READ",
            "policy-pulse-intelligence", "SERVICE_AI_READ",
            "policy-pulse-monitoring", "SERVICE_METRICS_READ");

    public static OAuth2TokenValidator<Jwt> validator(String issuer, String audience) {
        OAuth2TokenValidator<Jwt> required = jwt -> {
            if (jwt.getExpiresAt() == null || jwt.getSubject() == null || jwt.getSubject().isBlank()
                    || jwt.getAudience() == null || !jwt.getAudience().contains(audience)) {
                return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Required JWT claims are invalid", null));
            }
            return OAuth2TokenValidatorResult.success();
        };
        return new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefaultWithIssuer(issuer), required);
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        Set<GrantedAuthority> authorities = new HashSet<>();
        String client = jwt.getClaimAsString("azp");
        Object realm = jwt.getClaim("realm_access");
        if (realm instanceof Map<?, ?> claims && claims.get("roles") instanceof Collection<?> roles) {
            for (Object value : roles) {
                if (value instanceof String role && (("policy-pulse-ui".equals(client) && STAFF.contains(role))
                        || (client != null && role.equals(MACHINES.get(client))))) {
                    authorities.add(new SimpleGrantedAuthority("ROLE_" + role));
                }
            }
        }
        return new JwtAuthenticationToken(jwt, authorities, jwt.getSubject());
    }
}
