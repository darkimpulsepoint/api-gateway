package by.darkimpulsepoint.apigateway.controller;

import by.darkimpulsepoint.apigateway.dto.RegisterRequest;
import by.darkimpulsepoint.apigateway.dto.RegisterResponse;
import by.darkimpulsepoint.apigateway.service.RegistrationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.net.URI;

@RestController
@RequiredArgsConstructor
public class RegistrationController {

    private final RegistrationService registrationService;

    @PostMapping("/api/v1/auth/register")
    public Mono<ResponseEntity<RegisterResponse>> register(@Valid @RequestBody RegisterRequest request) {
        return registrationService.register(request)
                .map(response -> ResponseEntity
                        .created(URI.create("/api/v1/users/" + response.user().id()))
                        .body(response));
    }
}
