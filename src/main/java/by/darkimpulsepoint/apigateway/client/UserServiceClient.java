package by.darkimpulsepoint.apigateway.client;

import by.darkimpulsepoint.apigateway.dto.UserRequest;
import by.darkimpulsepoint.apigateway.dto.UserResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

@Component
public class UserServiceClient {

    private static final String SERVICE = "user-service";
    private static final String USERS = "/api/v1/users";

    private final WebClient webClient;

    public UserServiceClient(@Qualifier("userServiceWebClient") WebClient webClient) {
        this.webClient = webClient;
    }

    public Mono<UserResponse> createUser(UserRequest request, String adminToken) {
        return webClient.post()
                .uri(USERS)
                .headers(headers -> headers.setBearerAuth(adminToken))
                .bodyValue(request)
                .retrieve()
                .onStatus(HttpStatusCode::isError, response -> DownstreamErrors.toException(SERVICE, response))
                .bodyToMono(UserResponse.class)
                .onErrorMap(ex -> DownstreamErrors.translate(SERVICE, ex));
    }

    public Mono<Void> deleteUser(Long userId, String adminToken) {
        return webClient.delete()
                .uri(USERS + "/{id}", userId)
                .headers(headers -> headers.setBearerAuth(adminToken))
                .retrieve()
                .onStatus(status -> status.value() == HttpStatus.NOT_FOUND.value(), response -> Mono.empty())
                .onStatus(HttpStatusCode::isError, response -> DownstreamErrors.toException(SERVICE, response))
                .toBodilessEntity()
                .then()
                .onErrorMap(ex -> DownstreamErrors.translate(SERVICE, ex));
    }
}
