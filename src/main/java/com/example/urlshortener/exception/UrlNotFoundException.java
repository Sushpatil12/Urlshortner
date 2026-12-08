package com.example.urlshortener.exception;

import org.springframework.http.HttpStatus;

public class UrlNotFoundException extends UrlShortenerException {
    public UrlNotFoundException(String code) {
        super(HttpStatus.NOT_FOUND, "No link found for code '" + code + "'");
    }
}
