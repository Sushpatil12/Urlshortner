package com.example.urlshortener.exception;

import org.springframework.http.HttpStatus;

/**
 * Base class for all business exceptions in this application.
 * Each subclass carries the HTTP status it should produce, so the
 * GlobalExceptionHandler needs only one handler for all of them.
 */
public abstract class UrlShortenerException extends RuntimeException {

    private final HttpStatus status;

    protected UrlShortenerException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
