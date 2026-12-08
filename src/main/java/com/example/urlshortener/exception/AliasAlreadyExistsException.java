package com.example.urlshortener.exception;

import org.springframework.http.HttpStatus;

public class AliasAlreadyExistsException extends UrlShortenerException {
    public AliasAlreadyExistsException(String alias) {
        super(HttpStatus.CONFLICT, "The alias '" + alias + "' is not available");
    }
}
