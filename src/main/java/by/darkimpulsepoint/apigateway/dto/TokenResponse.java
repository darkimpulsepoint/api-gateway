package by.darkimpulsepoint.apigateway.dto;

public record TokenResponse(String accessToken, String refreshToken, String tokenType, long expiresIn) {
}
