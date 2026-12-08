package com.example.urlshortener.exception;

import org.springframework.http.HttpStatus;

public class InvalidUrlException extends UrlShortenerException {
    public InvalidUrlException(String message) {
        super(HttpStatus.BAD_REQUEST, message);
    }
}
