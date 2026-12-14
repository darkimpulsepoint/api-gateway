package by.darkimpulsepoint.apigateway.integration;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.time.Duration;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;

class GatewaySecurityIntegrationTest extends AbstractGatewayIntegrationTest {

    private static final String USER_JSON = """
            {"id": 7, "name": "Ivan", "email": "ivan@mail.com"}""";

    @Test
    void request_withoutToken_returns401AndIsNotRouted() {
        client.get().uri("/api/v1/users/7")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().valueEquals(HttpHeaders.WWW_AUTHENTICATE, "Bearer")
                .expectBody()
                .jsonPath("$.status").isEqualTo(401)
                .jsonPath("$.message").isEqualTo("Authentication is required")
                .jsonPath("$.path").isEqualTo("/api/v1/users/7");

        USER_SERVICE.verify(0, anyRequestedFor(anyUrl()));
    }

    @Test
    void request_withInvalidSignature_returns401() {
        String token = accessToken(7L, "USER");
        String tampered = token.substring(0, token.length() - 4) + "abcd";

        client.get().uri("/api/v1/users/7")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tampered)
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody().jsonPath("$.message").isEqualTo("Invalid or expired access token");

        USER_SERVICE.verify(0, anyRequestedFor(anyUrl()));
    }

    @Test
    void request_withExpiredToken_returns401() {
        String expired = token(7L, "USER", "access", Duration.ofMinutes(-5));

        client.get().uri("/api/v1/users/7")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + expired)
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void request_withRefreshToken_returns401() {
        String refresh = token(7L, "USER", "refresh", Duration.ofDays(7));

        client.get().uri("/api/v1/users/7")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + refresh)
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void request_withValidToken_isRoutedToUserServiceWithTheToken() {
        String token = accessToken(7L, "USER");
        USER_SERVICE.stubFor(get(urlEqualTo("/api/v1/users/7")).willReturn(aResponse()
                .withHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .withBody(USER_JSON)));

        client.get().uri("/api/v1/users/7")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.email").isEqualTo("ivan@mail.com");

        USER_SERVICE.verify(getRequestedFor(urlEqualTo("/api/v1/users/7"))
                .withHeader(HttpHeaders.AUTHORIZATION, equalTo("Bearer " + token)));
    }

    @Test
    void serviceErrors_arePassedThrough() {
        USER_SERVICE.stubFor(get(urlEqualTo("/api/v1/users/8")).willReturn(aResponse()
                .withStatus(403)
                .withHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .withBody("{\"status\": 403, \"message\": \"Access denied\"}")));

        client.get().uri("/api/v1/users/8")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken(7L, "USER"))
                .exchange()
                .expectStatus().isForbidden()
                .expectBody().jsonPath("$.message").isEqualTo("Access denied");
    }

    @Test
    void cardsRoute_goesToUserService() {
        USER_SERVICE.stubFor(get(urlEqualTo("/api/v1/cards/3")).willReturn(aResponse().withStatus(200)));

        client.get().uri("/api/v1/cards/3")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken(7L, "USER"))
                .exchange()
                .expectStatus().isOk();

        USER_SERVICE.verify(getRequestedFor(urlEqualTo("/api/v1/cards/3")));
    }

    @Test
    void ordersAndItems_goToOrderService() {
        ORDER_SERVICE.stubFor(get(anyUrl()).willReturn(aResponse().withStatus(200)));
        String token = "Bearer " + accessToken(7L, "USER");

        client.get().uri("/api/v1/orders/1").header(HttpHeaders.AUTHORIZATION, token)
                .exchange().expectStatus().isOk();
        client.get().uri("/api/v1/items").header(HttpHeaders.AUTHORIZATION, token)
                .exchange().expectStatus().isOk();
        client.get().uri("/api/v1/users/7/orders?page=0").header(HttpHeaders.AUTHORIZATION, token)
                .exchange().expectStatus().isOk();

        ORDER_SERVICE.verify(getRequestedFor(urlEqualTo("/api/v1/orders/1")));
        ORDER_SERVICE.verify(getRequestedFor(urlEqualTo("/api/v1/items")));
        ORDER_SERVICE.verify(getRequestedFor(urlEqualTo("/api/v1/users/7/orders?page=0")));
        USER_SERVICE.verify(0, anyRequestedFor(anyUrl()));
    }

    @Test
    void payments_goToPaymentService() {
        PAYMENT_SERVICE.stubFor(get(anyUrl()).willReturn(aResponse().withStatus(200)));
        String token = "Bearer " + accessToken(7L, "USER");

        client.get().uri("/api/payments?orderId=105&status=SUCCESS").header(HttpHeaders.AUTHORIZATION, token)
                .exchange().expectStatus().isOk();
        client.get().uri("/api/payments/users/7/summary").header(HttpHeaders.AUTHORIZATION, token)
                .exchange().expectStatus().isOk();

        PAYMENT_SERVICE.verify(getRequestedFor(urlEqualTo("/api/payments?orderId=105&status=SUCCESS")));
        PAYMENT_SERVICE.verify(getRequestedFor(urlEqualTo("/api/payments/users/7/summary")));
    }

    @Test
    void login_isPublic_evenWithStaleToken() {
        AUTH_SERVICE.stubFor(post(urlEqualTo("/api/v1/auth/login")).willReturn(aResponse()
                .withHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .withBody("{\"accessToken\": \"a\", \"refreshToken\": \"r\"}")));

        client.post().uri("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"login\": \"ivan\", \"password\": \"password123\"}")
                .exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.accessToken").isEqualTo("a");

        client.post().uri("/api/v1/auth/login")
                .header(HttpHeaders.AUTHORIZATION, "Bearer stale-token")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"login\": \"ivan\", \"password\": \"password123\"}")
                .exchange()
                .expectStatus().isOk();

        AUTH_SERVICE.verify(2, postRequestedFor(urlEqualTo("/api/v1/auth/login")));
    }

    @Test
    void refresh_withoutToken_returns401AndIsNotRouted() {
        client.post().uri("/api/v1/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"refreshToken\": \"r\"}")
                .exchange()
                .expectStatus().isUnauthorized();

        AUTH_SERVICE.verify(0, anyRequestedFor(anyUrl()));
    }

    @Test
    void refresh_withValidToken_isRoutedToAuthService() {
        AUTH_SERVICE.stubFor(post(urlEqualTo("/api/v1/auth/refresh")).willReturn(aResponse().withStatus(200)));

        client.post().uri("/api/v1/auth/refresh")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken(7L, "USER"))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"refreshToken\": \"r\"}")
                .exchange()
                .expectStatus().isOk();

        AUTH_SERVICE.verify(postRequestedFor(urlEqualTo("/api/v1/auth/refresh")));
    }

    @Test
    void otherAuthEndpoints_requireToken() {
        client.post().uri("/api/v1/auth/credentials")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"login\": \"x\", \"password\": \"password123\", \"userId\": 1}")
                .exchange()
                .expectStatus().isUnauthorized();
        client.post().uri("/api/v1/auth/validate")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"token\": \"t\"}")
                .exchange()
                .expectStatus().isUnauthorized();

        AUTH_SERVICE.verify(0, anyRequestedFor(anyUrl()));
    }

    @Test
    void loginViaGet_isNotPublic() {
        client.get().uri("/api/v1/auth/login")
                .exchange()
                .expectStatus().isUnauthorized();

        AUTH_SERVICE.verify(0, anyRequestedFor(urlPathEqualTo("/api/v1/auth/login")));
    }
}
