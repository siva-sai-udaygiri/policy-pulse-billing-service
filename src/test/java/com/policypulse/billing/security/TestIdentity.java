package com.policypulse.billing.security;
import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.*;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.*;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;

/** Ephemeral test keys and a real JWKS HTTP endpoint; no decoder mocks. */
final class TestIdentity {
    static final String ISSUER = "https://issuer.example.test/realms/policy-pulse";
    final RSAKey key;
    final HttpServer server;
    TestIdentity() {
        try {
            key = new RSAKeyGenerator(2048).keyID(UUID.randomUUID().toString()).generate();
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/certs", exchange -> {
                byte[] json = new JWKSet(key.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, json.length);
                exchange.getResponseBody().write(json); exchange.close();
            });
            server.start();
        } catch (Exception ex) { throw new IllegalStateException(ex); }
    }
    String jwks() { return "http://127.0.0.1:" + server.getAddress().getPort() + "/certs"; }
    String token(String role) { return token("billing-service", ISSUER, "policy-pulse-ui", role, 300, key); }
    String machine(String client, String role) { return token("billing-service", ISSUER, client, role, 300, key); }
    String token(String audience, String issuer, String client, String role, long expiresIn, RSAKey signer) {
        try {
            Instant now=Instant.now();
            JWTClaimsSet claims=new JWTClaimsSet.Builder().issuer(issuer).audience(audience).subject("user-a")
                    .issueTime(Date.from(now.minusSeconds(10))).expirationTime(Date.from(now.plusSeconds(expiresIn)))
                    .claim("azp",client).claim("customer_id","1")
                    .claim("realm_access",Map.of("roles",role.isBlank()?List.of():List.of(role))).build();
            SignedJWT jwt=new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(),claims);
            jwt.sign(new RSASSASigner(signer)); return jwt.serialize();
        } catch(Exception ex) { throw new IllegalStateException(ex); }
    }
}
