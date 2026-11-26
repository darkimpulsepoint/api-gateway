package by.darkimpulsepoint.apigateway.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record RegisterRequest(
        @NotBlank(message = "login must not be blank")
        @Size(min = 3, max = 100, message = "login must be between 3 and 100 characters")
        @Pattern(regexp = "[A-Za-z0-9._@-]+", message = "login may contain only letters, digits and . _ @ -")
        String login,

        @NotBlank(message = "password must not be blank")
        @Size(min = 8, max = 72, message = "password must be between 8 and 72 characters")
        String password,

        @NotBlank(message = "name must not be blank")
        @Size(max = 100, message = "name must be at most 100 characters")
        String name,

        @NotBlank(message = "surname must not be blank")
        @Size(max = 100, message = "surname must be at most 100 characters")
        String surname,

        @NotNull(message = "birthDate must not be null")
        @Past(message = "birthDate must be in the past")
        LocalDate birthDate,

        @NotBlank(message = "email must not be blank")
        @Email(message = "email must be a valid email address")
        @Size(max = 255, message = "email must be at most 255 characters")
        String email) {

    @Override
    public String toString() {
        return "RegisterRequest[login=" + login + ", email=" + email + "]";
    }
}
