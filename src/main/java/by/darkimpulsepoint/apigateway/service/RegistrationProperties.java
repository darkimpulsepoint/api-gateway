package by.darkimpulsepoint.apigateway.service;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "registration")
public record RegistrationProperties(
        @NotBlank String adminLogin,
        @NotBlank String adminPassword) {

    @Override
    public String toString() {
        return "RegistrationProperties[adminLogin=" + adminLogin + "]";
    }
}
