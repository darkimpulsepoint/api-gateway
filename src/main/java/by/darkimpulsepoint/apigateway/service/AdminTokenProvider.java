package by.darkimpulsepoint.apigateway.service;

import by.darkimpulsepoint.apigateway.client.AuthServiceClient;
import by.darkimpulsepoint.apigateway.dto.LoginRequest;
import by.darkimpulsepoint.apigateway.dto.TokenResponse;
import by.darkimpulsepoint.apigateway.exception.ServiceUnavailableException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;

@Slf4j
@Component
@RequiredArgsConstructor
public class AdminTokenProvider {

    private static final Duration EXPIRY_MARGIN = Duration.ofSeconds(30);

    private final AuthServiceClient authServiceClient;
    private final RegistrationProperties properties;
    private final AtomicReference<Mono<String>> token = new AtomicReference<>();

    public Mono<String> getToken() {
        return token.updateAndGet(current -> current != null ? current : login());
    }

    public void invalidate() {
        token.set(null);
    }

    private Mono<String> login() {
        return Mono.defer(() -> authServiceClient.login(
                        new LoginRequest(properties.adminLogin(), properties.adminPassword())))
                .onErrorMap(ex -> {
                    log.error("Admin login to auth-service failed (if auth-service is up, check ADMIN_LOGIN and "
                            + "ADMIN_PASSWORD): {}", ex.getMessage());
                    return new ServiceUnavailableException("Registration is unavailable, try again later", ex);
                })
                .cache(AdminTokenProvider::timeToLive, ex -> Duration.ZERO, () -> Duration.ZERO)
                .map(TokenResponse::accessToken);
    }

    private static Duration timeToLive(TokenResponse response) {
        Duration ttl = Duration.ofSeconds(response.expiresIn()).minus(EXPIRY_MARGIN);
        return ttl.isNegative() ? Duration.ZERO : ttl;
    }
}
