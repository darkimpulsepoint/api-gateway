package by.darkimpulsepoint.apigateway.exception;

import lombok.Getter;

@Getter
public class DownstreamClientException extends RuntimeException {

    private final transient ApiError error;

    public DownstreamClientException(ApiError error) {
        super(error.message());
        this.error = error;
    }
}
