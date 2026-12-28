package by.darkimpulsepoint.apigateway.integration;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
abstract class AbstractGatewayIntegrationTest {

    protected static final String ADMIN_LOGIN = "admin";
    protected static final String ADMIN_PASSWORD = "admin-password";

    protected static final WireMockServer AUTH_SERVICE = new WireMockServer(wireMockConfig().dynamicPort());
    protected static final WireMockServer USER_SERVICE = new WireMockServer(wireMockConfig().dynamicPort());
    protected static final WireMockServer ORDER_SERVICE = new WireMockServer(wireMockConfig().dynamicPort());
    protected static final WireMockServer PAYMENT_SERVICE = new WireMockServer(wireMockConfig().dynamicPort());

    private static final WireMockServer JWKS = new WireMockServer(wireMockConfig().dynamicPort());

    private static final RSAKey SIGNING_KEY = generateKey();
    private static final JwtEncoder JWT_ENCODER = new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(SIGNING_KEY)));

    static {
        AUTH_SERVICE.start();
        USER_SERVICE.start();
        ORDER_SERVICE.start();
        PAYMENT_SERVICE.start();
        JWKS.start();
        JWKS.stubFor(get(urlPathEqualTo("/.well-known/jwks.json")).willReturn(aResponse()
                .withHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .withBody(new JWKSet(SIGNING_KEY.toPublicJWK()).toString())));
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("AUTH_SERVICE_URL", AUTH_SERVICE::baseUrl);
        registry.add("USER_SERVICE_URL", USER_SERVICE::baseUrl);
        registry.add("ORDER_SERVICE_URL", ORDER_SERVICE::baseUrl);
        registry.add("PAYMENT_SERVICE_URL", PAYMENT_SERVICE::baseUrl);
        registry.add("security.jwt.jwk-set-uri", () -> JWKS.baseUrl() + "/.well-known/jwks.json");
        registry.add("registration.admin-login", () -> ADMIN_LOGIN);
        registry.add("registration.admin-password", () -> ADMIN_PASSWORD);
        registry.add("downstream.read-timeout", () -> "1s");
    }

    @Autowired
    protected WebTestClient client;

    @BeforeEach
    void resetServices() {
        AUTH_SERVICE.resetAll();
        USER_SERVICE.resetAll();
        ORDER_SERVICE.resetAll();
        PAYMENT_SERVICE.resetAll();
    }

    protected static String accessToken(Long userId, String role) {
        return token(userId, role, "access", Duration.ofMinutes(15));
    }

    protected static String token(Long userId, String role, String type, Duration lifetime) {
        Instant now = Instant.now();
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer("auth-service")
                .subject("user-" + userId)
                .issuedAt(now.minus(Duration.ofMinutes(30)))
                .expiresAt(now.plus(lifetime))
                .id(UUID.randomUUID().toString())
                .claim("role", role)
                .claim("type", type);
        if (userId != null) {
            claims.claim("userId", userId);
        }
        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).build();
        return JWT_ENCODER.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
    }

    private static RSAKey generateKey() {
        try {
            return new RSAKeyGenerator(2048).keyID("test-key").algorithm(JWSAlgorithm.RS256).generate();
        } catch (JOSEException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
