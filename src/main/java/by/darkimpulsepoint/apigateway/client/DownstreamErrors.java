package by.darkimpulsepoint.apigateway.client;

import by.darkimpulsepoint.apigateway.exception.ApiError;
import by.darkimpulsepoint.apigateway.exception.DownstreamClientException;
import by.darkimpulsepoint.apigateway.exception.ServiceUnavailableException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import reactor.core.publisher.Mono;

import java.util.concurrent.TimeoutException;

@Slf4j
final class DownstreamErrors {

    private DownstreamErrors() {
    }

    static Mono<? extends Throwable> toException(String service, ClientResponse response) {
        HttpStatusCode status = response.statusCode();
        if (status.value() == HttpStatus.BAD_REQUEST.value() || status.value() == HttpStatus.CONFLICT.value()) {
            HttpStatus resolved = HttpStatus.valueOf(status.value());
            ApiError fallback = ApiError.of(status.value(), resolved.getReasonPhrase(),
                    service + " rejected the request", null);
            return response.bodyToMono(ApiError.class)
                    .onErrorResume(ex -> Mono.empty())
                    .defaultIfEmpty(fallback)
                    .map(DownstreamClientException::new);
        }
        return response.releaseBody().then(Mono.fromSupplier(() -> {
            log.error("{} answered {} to the gateway", service, status);
            return new ServiceUnavailableException(service + " is unavailable, try again later");
        }));
    }

    static Throwable translate(String service, Throwable ex) {
        if (ex instanceof WebClientRequestException || ex instanceof TimeoutException) {
            log.error("{} is not reachable: {}", service, ex.toString());
            return new ServiceUnavailableException(service + " is unavailable, try again later", ex);
        }
        return ex;
    }
}
