package by.darkimpulsepoint.apigateway.dto;

import java.time.Instant;

public record CredentialResponse(Long id, String login, Long userId, String role, Instant createdAt) {
}
