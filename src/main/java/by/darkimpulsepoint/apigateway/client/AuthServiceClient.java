package by.darkimpulsepoint.apigateway.client;

import by.darkimpulsepoint.apigateway.dto.CredentialResponse;
import by.darkimpulsepoint.apigateway.dto.LoginRequest;
import by.darkimpulsepoint.apigateway.dto.SaveCredentialsRequest;
import by.darkimpulsepoint.apigateway.dto.TokenResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

@Component
public class AuthServiceClient {

    private static final String SERVICE = "auth-service";
    private static final String AUTH = "/api/v1/auth";

    private final WebClient webClient;

    public AuthServiceClient(@Qualifier("authServiceWebClient") WebClient webClient) {
        this.webClient = webClient;
    }

    public Mono<TokenResponse> login(LoginRequest request) {
        return webClient.post()
                .uri(AUTH + "/login")
                .bodyValue(request)
                .retrieve()
                .onStatus(HttpStatusCode::isError, response -> DownstreamErrors.toException(SERVICE, response))
                .bodyToMono(TokenResponse.class)
                .onErrorMap(ex -> DownstreamErrors.translate(SERVICE, ex));
    }

    public Mono<CredentialResponse> saveCredentials(SaveCredentialsRequest request, String adminToken) {
        return webClient.post()
                .uri(AUTH + "/credentials")
                .headers(headers -> headers.setBearerAuth(adminToken))
                .bodyValue(request)
                .retrieve()
                .onStatus(HttpStatusCode::isError, response -> DownstreamErrors.toException(SERVICE, response))
                .bodyToMono(CredentialResponse.class)
                .onErrorMap(ex -> DownstreamErrors.translate(SERVICE, ex));
    }

    public Mono<Void> deleteCredentials(Long userId, String adminToken) {
        return webClient.delete()
                .uri(AUTH + "/credentials/{userId}", userId)
                .headers(headers -> headers.setBearerAuth(adminToken))
                .retrieve()
                .onStatus(HttpStatusCode::isError, response -> DownstreamErrors.toException(SERVICE, response))
                .toBodilessEntity()
                .then()
                .onErrorMap(ex -> DownstreamErrors.translate(SERVICE, ex));
    }
}
