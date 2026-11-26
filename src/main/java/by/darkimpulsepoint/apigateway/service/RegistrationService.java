package by.darkimpulsepoint.apigateway.service;

import by.darkimpulsepoint.apigateway.client.AuthServiceClient;
import by.darkimpulsepoint.apigateway.client.UserServiceClient;
import by.darkimpulsepoint.apigateway.dto.RegisterRequest;
import by.darkimpulsepoint.apigateway.dto.RegisterResponse;
import by.darkimpulsepoint.apigateway.dto.SaveCredentialsRequest;
import by.darkimpulsepoint.apigateway.dto.UserRequest;
import by.darkimpulsepoint.apigateway.dto.UserResponse;
import by.darkimpulsepoint.apigateway.exception.DownstreamClientException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Slf4j
@Service
@RequiredArgsConstructor
public class RegistrationService {

    private final AdminTokenProvider adminTokenProvider;
    private final UserServiceClient userServiceClient;
    private final AuthServiceClient authServiceClient;

    public Mono<RegisterResponse> register(RegisterRequest request) {
        return adminTokenProvider.getToken().flatMap(adminToken -> userServiceClient
                .createUser(new UserRequest(request.name(), request.surname(), request.birthDate(), request.email()),
                        adminToken)
                .flatMap(user -> saveCredentials(request, user, adminToken)));
    }

    private Mono<RegisterResponse> saveCredentials(RegisterRequest request, UserResponse user, String adminToken) {
        return authServiceClient
                .saveCredentials(new SaveCredentialsRequest(request.login(), request.password(), user.id()), adminToken)
                .map(credentials -> new RegisterResponse(user, credentials.login(), credentials.role()))
                .onErrorResume(ex -> rollback(user.id(), adminToken, ex).then(Mono.error(ex)));
    }

    private Mono<Void> rollback(Long userId, String adminToken, Throwable cause) {
        log.warn("Saving credentials of user {} failed, rolling back the registration: {}",
                userId, cause.getMessage());
        Mono<Void> deleteCredentials = cause instanceof DownstreamClientException
                ? Mono.empty()
                : authServiceClient.deleteCredentials(userId, adminToken)
                        .onErrorResume(ex -> logRollbackFailure("credentials of user " + userId, ex));
        Mono<Void> deleteUser = userServiceClient.deleteUser(userId, adminToken)
                .doOnSuccess(ignored -> log.info("Registration of user {} rolled back", userId))
                .onErrorResume(ex -> logRollbackFailure("user " + userId, ex));
        return deleteCredentials.then(deleteUser);
    }

    private static Mono<Void> logRollbackFailure(String what, Throwable ex) {
        log.error("ROLLBACK FAILED: {} must be removed manually: {}", what, ex.getMessage());
        return Mono.empty();
    }
}
