package com.example.urlshortener.exception;

import org.springframework.http.HttpStatus;

/** Thrown when a unique short code could not be generated after several attempts. */
public class CodeGenerationException extends UrlShortenerException {
    public CodeGenerationException(int attempts) {
        super(HttpStatus.INTERNAL_SERVER_ERROR,
                "Could not generate a unique short code after " + attempts
                        + " attempts. Please try again.");
    }
}
