package com.huebid.backend.account.exception;

import org.springframework.http.HttpStatus;

public class LoginException extends RuntimeException {
    private final HttpStatus httpStatus;

    public LoginException(HttpStatus httpStatus, String message) {
        super(message);
        this.httpStatus = httpStatus;
    }

    public HttpStatus getHttpStatus() {
        return httpStatus;
    }
}
