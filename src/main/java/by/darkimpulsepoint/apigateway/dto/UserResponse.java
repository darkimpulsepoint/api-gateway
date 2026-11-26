package by.darkimpulsepoint.apigateway.dto;

import java.time.Instant;
import java.time.LocalDate;

public record UserResponse(
        Long id,
        String name,
        String surname,
        LocalDate birthDate,
        String email,
        Boolean active,
        Instant createdAt,
        Instant updatedAt) {
}
