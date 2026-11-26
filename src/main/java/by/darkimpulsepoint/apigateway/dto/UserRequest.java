package by.darkimpulsepoint.apigateway.dto;

import java.time.LocalDate;

public record UserRequest(String name, String surname, LocalDate birthDate, String email) {
}
