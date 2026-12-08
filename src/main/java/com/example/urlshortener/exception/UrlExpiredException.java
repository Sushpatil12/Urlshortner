package com.example.urlshortener.exception;

import org.springframework.http.HttpStatus;

public class UrlExpiredException extends UrlShortenerException {
    public UrlExpiredException(String code) {
        super(HttpStatus.GONE, "The link '" + code + "' has expired");
    }
}
