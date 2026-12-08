package com.example.urlshortener.mapper;

import com.example.urlshortener.dto.UrlResponse;
import com.example.urlshortener.entity.Url;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.Instant;

/**
 * Converts between the API's DTOs and the database entity, so the controller
 * and the service never build these objects by hand.
 */
@Component
public class UrlMapper {

    private final String baseUrl;

    public UrlMapper(@Value("${app.base-url}") String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public Url toEntity(String originalUrl, String shortCode, Instant expiresAt) {
        Url url = new Url();
        url.setOriginalUrl(originalUrl);
        url.setShortCode(shortCode);
        url.setExpiresAt(expiresAt);
        return url;
    }

    public UrlResponse toResponse(Url url) {
        // Built from config, not the request's Host header (which can be wrong behind a proxy).
        String shortUrl = UriComponentsBuilder.fromUriString(baseUrl)
                .path("/{code}")
                .buildAndExpand(url.getShortCode())
                .toUriString();

        return new UrlResponse(
                url.getShortCode(),
                shortUrl,
                url.getOriginalUrl(),
                url.getExpiresAt());
    }
}
