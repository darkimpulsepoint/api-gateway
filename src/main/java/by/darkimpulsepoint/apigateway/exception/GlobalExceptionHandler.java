package by.darkimpulsepoint.apigateway.exception;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.support.WebExchangeBindException;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.ServerWebInputException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(WebExchangeBindException.class)
    public ResponseEntity<ApiError> handleValidation(WebExchangeBindException ex, ServerWebExchange exchange) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (FieldError fieldError : ex.getFieldErrors()) {
            errors.putIfAbsent(fieldError.getField(), fieldError.getDefaultMessage());
        }
        HttpStatus status = HttpStatus.BAD_REQUEST;
        return ResponseEntity.status(status).body(new ApiError(Instant.now(), status.value(),
                status.getReasonPhrase(), "Validation failed", path(exchange), errors));
    }

    @ExceptionHandler(ServerWebInputException.class)
    public ResponseEntity<ApiError> handleUnreadableBody(ServerWebInputException ex, ServerWebExchange exchange) {
        return error(HttpStatus.BAD_REQUEST, "Malformed request body", exchange);
    }

    @ExceptionHandler(DownstreamClientException.class)
    public ResponseEntity<ApiError> handleDownstream(DownstreamClientException ex, ServerWebExchange exchange) {
        ApiError error = ex.getError();
        HttpStatus status = HttpStatus.valueOf(error.status());
        String reason = error.error() != null ? error.error() : status.getReasonPhrase();
        return ResponseEntity.status(status).body(new ApiError(Instant.now(), status.value(),
                reason, error.message(), path(exchange), error.validationErrors()));
    }

    @ExceptionHandler(ServiceUnavailableException.class)
    public ResponseEntity<ApiError> handleUnavailable(ServiceUnavailableException ex, ServerWebExchange exchange) {
        return error(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage(), exchange);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnexpected(Exception ex, ServerWebExchange exchange) {
        log.error("Unexpected error on {}", path(exchange), ex);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "Unexpected error", exchange);
    }

    private static ResponseEntity<ApiError> error(HttpStatus status, String message, ServerWebExchange exchange) {
        return ResponseEntity.status(status)
                .body(ApiError.of(status.value(), status.getReasonPhrase(), message, path(exchange)));
    }

    private static String path(ServerWebExchange exchange) {
        return exchange.getRequest().getPath().value();
    }
}
