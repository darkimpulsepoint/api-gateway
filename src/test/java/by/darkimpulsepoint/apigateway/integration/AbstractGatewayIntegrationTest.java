package by.darkimpulsepoint.apigateway.integration;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
abstract class AbstractGatewayIntegrationTest {

    protected static final String JWT_SECRET = "test-secret-key-for-gateway-tests-hs256";
    protected static final String ADMIN_LOGIN = "admin";
    protected static final String ADMIN_PASSWORD = "admin-password";

    protected static final WireMockServer AUTH_SERVICE = new WireMockServer(wireMockConfig().dynamicPort());
    protected static final WireMockServer USER_SERVICE = new WireMockServer(wireMockConfig().dynamicPort());
    protected static final WireMockServer ORDER_SERVICE = new WireMockServer(wireMockConfig().dynamicPort());

    private static final JwtEncoder JWT_ENCODER = new NimbusJwtEncoder(new ImmutableSecret<>(
            new SecretKeySpec(JWT_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256")));

    static {
        AUTH_SERVICE.start();
        USER_SERVICE.start();
        ORDER_SERVICE.start();
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("AUTH_SERVICE_URL", AUTH_SERVICE::baseUrl);
        registry.add("USER_SERVICE_URL", USER_SERVICE::baseUrl);
        registry.add("ORDER_SERVICE_URL", ORDER_SERVICE::baseUrl);
        registry.add("security.jwt.secret", () -> JWT_SECRET);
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
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return JWT_ENCODER.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
    }
}
