package com.huebid.backend.product.draft;

import org.springframework.http.HttpStatus;

public class PrdApiException extends RuntimeException {
    private final HttpStatus status;

    public PrdApiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus status() { return status; }
}
