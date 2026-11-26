package by.darkimpulsepoint.apigateway.client;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

@Validated
@ConfigurationProperties(prefix = "downstream")
public record DownstreamProperties(
        @NotBlank String authServiceUrl,
        @NotBlank String userServiceUrl,
        @NotNull Duration connectTimeout,
        @NotNull Duration readTimeout) {
}
