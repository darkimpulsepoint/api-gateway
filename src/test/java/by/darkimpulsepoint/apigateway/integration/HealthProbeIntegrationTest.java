package by.darkimpulsepoint.apigateway.integration;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;

class HealthProbeIntegrationTest extends AbstractGatewayIntegrationTest {

    @ParameterizedTest
    @ValueSource(strings = {"/actuator/health/liveness", "/actuator/health/readiness"})
    void probe_withoutToken_returnsUpAndIsNotRouted(String path) {
        client.get().uri(path)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.status").isEqualTo("UP");

        AUTH_SERVICE.verify(0, anyRequestedFor(anyUrl()));
        USER_SERVICE.verify(0, anyRequestedFor(anyUrl()));
        ORDER_SERVICE.verify(0, anyRequestedFor(anyUrl()));
        PAYMENT_SERVICE.verify(0, anyRequestedFor(anyUrl()));
    }
}
