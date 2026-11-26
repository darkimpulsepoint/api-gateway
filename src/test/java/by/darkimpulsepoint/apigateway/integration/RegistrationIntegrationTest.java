package by.darkimpulsepoint.apigateway.integration;

import by.darkimpulsepoint.apigateway.service.AdminTokenProvider;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.http.Fault;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.util.Map;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.delete;
import static com.github.tomakehurst.wiremock.client.WireMock.deleteRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;

class RegistrationIntegrationTest extends AbstractGatewayIntegrationTest {

    private static final String REGISTER = "/api/v1/auth/register";
    private static final String LOGIN = "/api/v1/auth/login";
    private static final String CREDENTIALS = "/api/v1/auth/credentials";
    private static final String USERS = "/api/v1/users";
    private static final String ADMIN_TOKEN = "admin-access-token";

    private static final Map<String, Object> REQUEST = Map.of(
            "login", "ivan",
            "password", "password123",
            "name", "Ivan",
            "surname", "Petrov",
            "birthDate", "1995-05-20",
            "email", "ivan@mail.com");

    private static final String CREATED_USER = """
            {"id": 7, "name": "Ivan", "surname": "Petrov", "birthDate": "1995-05-20",
             "email": "ivan@mail.com", "active": true}""";

    @Autowired
    private AdminTokenProvider adminTokenProvider;

    @BeforeEach
    void stubAdminLoginAndRollbacks() {
        adminTokenProvider.invalidate();
        AUTH_SERVICE.stubFor(post(urlEqualTo(LOGIN))
                .withRequestBody(equalToJson("{\"login\": \"admin\", \"password\": \"admin-password\"}"))
                .willReturn(json(200, "{\"accessToken\": \"" + ADMIN_TOKEN + "\", \"refreshToken\": \"r\","
                        + " \"tokenType\": \"Bearer\", \"expiresIn\": 900}")));
        USER_SERVICE.stubFor(delete(urlEqualTo(USERS + "/7")).willReturn(aResponse().withStatus(204)));
        AUTH_SERVICE.stubFor(delete(urlEqualTo(CREDENTIALS + "/7")).willReturn(aResponse().withStatus(204)));
    }

    @Test
    void register_createsUserThenCredentials() {
        stubCreateUser(json(201, CREATED_USER));
        stubSaveCredentials(json(201, "{\"id\": 1, \"login\": \"ivan\", \"userId\": 7, \"role\": \"USER\"}"));

        register()
                .expectStatus().isCreated()
                .expectHeader().valueEquals(HttpHeaders.LOCATION, "/api/v1/users/7")
                .expectBody()
                .jsonPath("$.user.id").isEqualTo(7)
                .jsonPath("$.user.email").isEqualTo("ivan@mail.com")
                .jsonPath("$.login").isEqualTo("ivan")
                .jsonPath("$.role").isEqualTo("USER")
                .jsonPath("$.password").doesNotExist();

        USER_SERVICE.verify(postRequestedFor(urlEqualTo(USERS))
                .withHeader(HttpHeaders.AUTHORIZATION, equalTo("Bearer " + ADMIN_TOKEN))
                .withRequestBody(equalToJson("""
                        {"name": "Ivan", "surname": "Petrov", "birthDate": "1995-05-20",
                         "email": "ivan@mail.com"}""")));
        AUTH_SERVICE.verify(postRequestedFor(urlEqualTo(CREDENTIALS))
                .withHeader(HttpHeaders.AUTHORIZATION, equalTo("Bearer " + ADMIN_TOKEN))
                .withRequestBody(equalToJson("{\"login\": \"ivan\", \"password\": \"password123\", \"userId\": 7}")));
        USER_SERVICE.verify(0, deleteRequestedFor(anyUrl()));
    }

    @Test
    void adminToken_isReusedBetweenRegistrations() {
        stubCreateUser(json(201, CREATED_USER));
        stubSaveCredentials(json(201, "{\"id\": 1, \"login\": \"ivan\", \"userId\": 7, \"role\": \"USER\"}"));

        register().expectStatus().isCreated();
        register().expectStatus().isCreated();

        AUTH_SERVICE.verify(1, postRequestedFor(urlEqualTo(LOGIN)));
        AUTH_SERVICE.verify(2, postRequestedFor(urlEqualTo(CREDENTIALS)));
    }

    @Test
    void register_withInvalidBody_returns400WithoutCallingServices() {
        client.post().uri(REGISTER)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("login", "i", "password", "short", "email", "not-an-email"))
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.path").isEqualTo(REGISTER)
                .jsonPath("$.validationErrors.login").exists()
                .jsonPath("$.validationErrors.password").exists()
                .jsonPath("$.validationErrors.email").exists()
                .jsonPath("$.validationErrors.name").exists()
                .jsonPath("$.validationErrors.birthDate").exists();

        AUTH_SERVICE.verify(0, anyRequestedFor(anyUrl()));
        USER_SERVICE.verify(0, anyRequestedFor(anyUrl()));
    }

    @Test
    void register_withMalformedJson_returns400() {
        client.post().uri(REGISTER)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{not json")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody().jsonPath("$.message").isEqualTo("Malformed request body");
    }

    @Test
    void register_withTakenEmail_returns409AndDoesNotSaveCredentials() {
        stubCreateUser(json(409, "{\"status\": 409, \"error\": \"Conflict\","
                + " \"message\": \"User with email ivan@mail.com already exists\", \"path\": \"/api/v1/users\"}"));

        register()
                .expectStatus().isEqualTo(409)
                .expectBody()
                .jsonPath("$.message").isEqualTo("User with email ivan@mail.com already exists")
                .jsonPath("$.path").isEqualTo(REGISTER);

        AUTH_SERVICE.verify(0, postRequestedFor(urlEqualTo(CREDENTIALS)));
        USER_SERVICE.verify(0, deleteRequestedFor(anyUrl()));
    }

    @Test
    void register_withTakenLogin_rollsBackUser() {
        stubCreateUser(json(201, CREATED_USER));
        stubSaveCredentials(json(409, "{\"status\": 409, \"error\": \"Conflict\","
                + " \"message\": \"Login ivan is already taken\"}"));

        register()
                .expectStatus().isEqualTo(409)
                .expectBody()
                .jsonPath("$.message").isEqualTo("Login ivan is already taken")
                .jsonPath("$.error").isEqualTo("Conflict");

        USER_SERVICE.verify(deleteRequestedFor(urlEqualTo(USERS + "/7"))
                .withHeader(HttpHeaders.AUTHORIZATION, equalTo("Bearer " + ADMIN_TOKEN)));
        // rejected request saved nothing in auth-service
        AUTH_SERVICE.verify(0, deleteRequestedFor(anyUrl()));
    }

    @Test
    void register_whenAuthServiceFails_rollsBackCredentialsAndUser() {
        stubCreateUser(json(201, CREATED_USER));
        stubSaveCredentials(aResponse().withStatus(500));

        register()
                .expectStatus().isEqualTo(503)
                .expectBody().jsonPath("$.message").isEqualTo("auth-service is unavailable, try again later");

        AUTH_SERVICE.verify(deleteRequestedFor(urlEqualTo(CREDENTIALS + "/7")));
        USER_SERVICE.verify(deleteRequestedFor(urlEqualTo(USERS + "/7")));
    }

    @Test
    void register_whenAuthServiceTimesOut_rollsBackCredentialsAndUser() {
        stubCreateUser(json(201, CREATED_USER));
        // read timeout in tests is 1s
        stubSaveCredentials(json(201, "{}").withFixedDelay(2000));

        register().expectStatus().isEqualTo(503);

        AUTH_SERVICE.verify(deleteRequestedFor(urlEqualTo(CREDENTIALS + "/7")));
        USER_SERVICE.verify(deleteRequestedFor(urlEqualTo(USERS + "/7")));
    }

    @Test
    void register_whenRollbackFails_returnsOriginalError() {
        stubCreateUser(json(201, CREATED_USER));
        stubSaveCredentials(json(409, "{\"status\": 409, \"message\": \"Login ivan is already taken\"}"));
        USER_SERVICE.stubFor(delete(urlEqualTo(USERS + "/7")).willReturn(aResponse().withStatus(500)));

        register()
                .expectStatus().isEqualTo(409)
                .expectBody().jsonPath("$.message").isEqualTo("Login ivan is already taken");

        USER_SERVICE.verify(deleteRequestedFor(urlEqualTo(USERS + "/7")));
    }

    @Test
    void register_whenUserAlreadyRemoved_rollbackSucceeds() {
        stubCreateUser(json(201, CREATED_USER));
        stubSaveCredentials(json(409, "{\"status\": 409, \"message\": \"Login ivan is already taken\"}"));
        USER_SERVICE.stubFor(delete(urlEqualTo(USERS + "/7")).willReturn(aResponse().withStatus(404)));

        register().expectStatus().isEqualTo(409);
    }

    @Test
    void register_whenUserServiceFails_returns503() {
        stubCreateUser(aResponse().withStatus(500));

        register()
                .expectStatus().isEqualTo(503)
                .expectBody().jsonPath("$.message").isEqualTo("user-service is unavailable, try again later");

        AUTH_SERVICE.verify(0, postRequestedFor(urlEqualTo(CREDENTIALS)));
    }

    @Test
    void register_whenAdminLoginRejected_returns503WithoutCreatingUser() {
        AUTH_SERVICE.stubFor(post(urlEqualTo(LOGIN)).willReturn(json(401, "{\"status\": 401}")));

        register()
                .expectStatus().isEqualTo(503)
                .expectBody().jsonPath("$.message").isEqualTo("Registration is unavailable, try again later");

        USER_SERVICE.verify(0, anyRequestedFor(anyUrl()));
    }

    @Test
    void register_whenAuthServiceIsDown_returns503() {
        AUTH_SERVICE.stubFor(post(urlEqualTo(LOGIN))
                .willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));

        register()
                .expectStatus().isEqualTo(503)
                .expectBody().jsonPath("$.message").isEqualTo("Registration is unavailable, try again later");

        USER_SERVICE.verify(0, anyRequestedFor(anyUrl()));
    }

    private WebTestClient.ResponseSpec register() {
        return client.post().uri(REGISTER)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(REQUEST)
                .exchange();
    }

    private static void stubCreateUser(ResponseDefinitionBuilder response) {
        USER_SERVICE.stubFor(post(urlEqualTo(USERS)).willReturn(response));
    }

    private static void stubSaveCredentials(ResponseDefinitionBuilder response) {
        AUTH_SERVICE.stubFor(post(urlEqualTo(CREDENTIALS)).willReturn(response));
    }

    private static ResponseDefinitionBuilder json(int status, String body) {
        return aResponse().withStatus(status)
                .withHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .withBody(body);
    }
}
