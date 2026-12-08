package com.example.urlshortener.service;

import com.example.urlshortener.dto.UrlRequest;
import com.example.urlshortener.entity.Url;
import com.example.urlshortener.exception.AliasAlreadyExistsException;
import com.example.urlshortener.exception.CodeGenerationException;
import com.example.urlshortener.exception.InvalidUrlException;
import com.example.urlshortener.exception.UrlExpiredException;
import com.example.urlshortener.exception.UrlNotFoundException;
import com.example.urlshortener.mapper.UrlMapper;
import com.example.urlshortener.repository.UrlRepository;
import com.example.urlshortener.util.Base62Encoder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.Instant;
import java.util.Set;

@Service
public class UrlService {

    private static final int CODE_LENGTH = 7;
    private static final int MAX_ATTEMPTS = 5;
    private static final Set<String> RESERVED_ALIASES =
            Set.of("api", "actuator", "health", "error", "swagger-ui", "v3");

    private final UrlRepository urlRepository;
    private final UrlMapper urlMapper;
    private final String ownHost;

    public UrlService(UrlRepository urlRepository,
                      UrlMapper urlMapper,
                      @Value("${app.base-url}") String baseUrl) {
        this.urlRepository = urlRepository;
        this.urlMapper = urlMapper;
        this.ownHost = URI.create(baseUrl).getHost();
    }

    /*
     * No @Transactional on purpose. In PostgreSQL a failed INSERT aborts the whole
     * transaction, so retrying inside one transaction would keep failing. Each
     * saveAndFlush() runs in its own transaction, so a collision only rolls back
     * that one attempt.
     */
    public Url createShortUrl(UrlRequest request) {
        String originalUrl = validateAndNormalize(request.url());

        if (request.alias() != null) {
            return saveWithAlias(originalUrl, request.alias(), request.expiresAt());
        }
        return saveWithRandomCode(originalUrl, request.expiresAt());
    }

    /** Returns the original URL for a code and records the click. */
    public String resolve(String code) {
        Url url = urlRepository.findByShortCode(code)
                .orElseThrow(() -> new UrlNotFoundException(code));

        if (url.getExpiresAt() != null && url.getExpiresAt().isBefore(Instant.now())) {
            throw new UrlExpiredException(code);
        }

        urlRepository.incrementClickCount(code);
        return url.getOriginalUrl();
    }

    private Url saveWithAlias(String originalUrl, String alias, Instant expiresAt) {
        if (RESERVED_ALIASES.contains(alias.toLowerCase())) {
            throw new AliasAlreadyExistsException(alias);
        }
        try {
            // The database unique constraint decides the winner, not a check in Java.
            return urlRepository.saveAndFlush(urlMapper.toEntity(originalUrl, alias, expiresAt));
        } catch (DataIntegrityViolationException e) {
            if (isShortCodeConflict(e)) {
                throw new AliasAlreadyExistsException(alias);
            }
            throw e; // any other database problem must not be disguised as "alias taken"
        }
    }

    private Url saveWithRandomCode(String originalUrl, Instant expiresAt) {
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            String code = Base62Encoder.generate(CODE_LENGTH);
            try {
                return urlRepository.saveAndFlush(urlMapper.toEntity(originalUrl, code, expiresAt));
            } catch (DataIntegrityViolationException e) {
                if (!isShortCodeConflict(e)) {
                    throw e;
                }
                // Genuine code collision (very rare): generate a new code and try again.
            }
        }
        throw new CodeGenerationException(MAX_ATTEMPTS);
    }

    /** True only when the failure is the unique constraint on short_code. */
    private boolean isShortCodeConflict(DataIntegrityViolationException e) {
        if (e.getCause() instanceof org.hibernate.exception.ConstraintViolationException cve
                && cve.getConstraintName() != null) {
            return cve.getConstraintName().toLowerCase().contains("short_code");
        }
        String message = e.getMostSpecificCause().getMessage();
        return message != null && message.toLowerCase().contains("short_code");
    }

    private String validateAndNormalize(String raw) {
        try {
            URI uri = new URI(raw.trim());
            String scheme = uri.getScheme();
            if (scheme == null
                    || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))) {
                throw new InvalidUrlException("Only http and https URLs are allowed");
            }
            String host = uri.getHost();
            if (host == null || host.isBlank()) {
                throw new InvalidUrlException("URL must contain a valid host");
            }
            if (host.equalsIgnoreCase(ownHost)) {
                throw new InvalidUrlException("Shortening links to this service is not allowed");
            }
            // Percent-encodes non-ASCII characters so the Location header is always valid.
            return uri.toASCIIString();
        } catch (URISyntaxException e) {
            throw new InvalidUrlException("Malformed URL");
        }
    }
}