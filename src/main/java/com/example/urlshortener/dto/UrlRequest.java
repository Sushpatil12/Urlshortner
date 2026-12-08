package com.example.urlshortener.dto;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public record UrlRequest(
        @NotBlank(message = "url is required")
        @Size(max = 2048, message = "url must be at most 2048 characters")
        String url,

        @Pattern(regexp = "^[A-Za-z0-9_-]{4,20}$",
                message = "alias must be 4-20 characters: letters, digits, '_' or '-'")
        String alias,

        @Future(message = "expiresAt must be in the future")
        Instant expiresAt
) {
}
