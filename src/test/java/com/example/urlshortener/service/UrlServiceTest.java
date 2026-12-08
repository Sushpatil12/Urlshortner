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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class UrlServiceTest {

    private static final String BASE_URL = "http://localhost:8080";

    @Mock
    private UrlRepository urlRepository;

    private UrlService urlService;

    @BeforeEach
    void setUp() {
        urlService = new UrlService(urlRepository, new UrlMapper(BASE_URL), BASE_URL);
    }

    // ---------- helpers ----------

    private void saveReturnsTheEntityItWasGiven() {
        when(urlRepository.saveAndFlush(any(Url.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private static DataIntegrityViolationException shortCodeConflict() {
        return new DataIntegrityViolationException(
                "duplicate key value violates unique constraint uk_urls_short_code");
    }

    private static DataIntegrityViolationException otherDatabaseError() {
        return new DataIntegrityViolationException(
                "null value in column original_url violates not-null constraint");
    }

    private static UrlRequest request(String url, String alias, Instant expiresAt) {
        return new UrlRequest(url, alias, expiresAt);
    }

    private static Url urlEntity(String code, String original, Instant expiresAt) {
        Url url = new Url();
        url.setShortCode(code);
        url.setOriginalUrl(original);
        url.setExpiresAt(expiresAt);
        return url;
    }

    // ---------- create: random code ----------

    @Test
    void createShortUrl_withoutAlias_generatesSevenCharacterBase62Code() {
        saveReturnsTheEntityItWasGiven();

        Url result = urlService.createShortUrl(request("https://example.com/page", null, null));

        assertThat(result.getShortCode()).matches("[0-9A-Za-z]{7}");
        assertThat(result.getOriginalUrl()).isEqualTo("https://example.com/page");
        verify(urlRepository, times(1)).saveAndFlush(any(Url.class));
    }

    @Test
    void createShortUrl_whenCodeCollides_retriesAndSucceeds() {
        when(urlRepository.saveAndFlush(any(Url.class)))
                .thenThrow(shortCodeConflict())
                .thenAnswer(inv -> inv.getArgument(0));

        Url result = urlService.createShortUrl(request("https://example.com", null, null));

        assertThat(result.getShortCode()).isNotBlank();
        verify(urlRepository, times(2)).saveAndFlush(any(Url.class));
    }

    @Test
    void createShortUrl_whenEveryAttemptCollides_throwsCodeGenerationException() {
        when(urlRepository.saveAndFlush(any(Url.class))).thenThrow(shortCodeConflict());

        assertThatThrownBy(() -> urlService.createShortUrl(request("https://example.com", null, null)))
                .isInstanceOf(CodeGenerationException.class);

        verify(urlRepository, times(5)).saveAndFlush(any(Url.class));
    }

    @Test
    void createShortUrl_whenFailureIsNotAShortCodeConflict_rethrowsWithoutRetry() {
        when(urlRepository.saveAndFlush(any(Url.class))).thenThrow(otherDatabaseError());

        assertThatThrownBy(() -> urlService.createShortUrl(request("https://example.com", null, null)))
                .isInstanceOf(DataIntegrityViolationException.class);

        verify(urlRepository, times(1)).saveAndFlush(any(Url.class));
    }

    // ---------- create: custom alias ----------

    @Test
    void createShortUrl_withAlias_usesTheAliasAsShortCode() {
        saveReturnsTheEntityItWasGiven();

        Url result = urlService.createShortUrl(request("https://example.com", "mylink", null));

        assertThat(result.getShortCode()).isEqualTo("mylink");
    }

    @Test
    void createShortUrl_withTakenAlias_throwsAliasAlreadyExists() {
        when(urlRepository.saveAndFlush(any(Url.class))).thenThrow(shortCodeConflict());

        assertThatThrownBy(() -> urlService.createShortUrl(request("https://example.com", "mylink", null)))
                .isInstanceOf(AliasAlreadyExistsException.class);
    }

    @Test
    void createShortUrl_withAlias_whenFailureIsNotAShortCodeConflict_doesNotReportAliasTaken() {
        when(urlRepository.saveAndFlush(any(Url.class))).thenThrow(otherDatabaseError());

        assertThatThrownBy(() -> urlService.createShortUrl(request("https://example.com", "mylink", null)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"health", "error", "actuator", "swagger-ui", "v3", "HEALTH"})
    void createShortUrl_withReservedAlias_isRejectedWithoutTouchingTheDatabase(String alias) {
        assertThatThrownBy(() -> urlService.createShortUrl(request("https://example.com", alias, null)))
                .isInstanceOf(AliasAlreadyExistsException.class);

        verifyNoInteractions(urlRepository);
    }

    // ---------- create: URL validation ----------

    @ParameterizedTest
    @ValueSource(strings = {
            "ftp://example.com/file",
            "mailto:someone@example.com",
            "javascript:alert(1)",
            "not a url",
            "www.example.com/page",
            "https:///path",
            "https://example.com/my page",
            "http://localhost:8080/abc",
            "HTTP://LOCALHOST:8080/abc",
            "http://localhost/abc"
    })
    void createShortUrl_withInvalidUrl_throwsInvalidUrlAndSavesNothing(String badUrl) {
        assertThatThrownBy(() -> urlService.createShortUrl(request(badUrl, null, null)))
                .isInstanceOf(InvalidUrlException.class);

        verifyNoInteractions(urlRepository);
    }

    @Test
    void createShortUrl_trimsSurroundingSpaces() {
        saveReturnsTheEntityItWasGiven();

        Url result = urlService.createShortUrl(request("  https://example.com/page  ", null, null));

        assertThat(result.getOriginalUrl()).isEqualTo("https://example.com/page");
    }

    @Test
    void createShortUrl_percentEncodesNonAsciiCharacters() {
        saveReturnsTheEntityItWasGiven();

        Url result = urlService.createShortUrl(request("https://example.com/\u0928\u092e\u0938\u094d\u0924\u0947", null, null));

        assertThat(result.getOriginalUrl()).matches("\\A\\p{ASCII}*\\z");
        assertThat(result.getOriginalUrl()).contains("%");
    }

    // ---------- resolve ----------

    @Test
    void resolve_withValidCode_returnsOriginalUrlAndCountsOneClick() {
        when(urlRepository.findByShortCode("abc1234"))
                .thenReturn(Optional.of(urlEntity("abc1234", "https://example.com/page", null)));

        String target = urlService.resolve("abc1234");

        assertThat(target).isEqualTo("https://example.com/page");
        verify(urlRepository, times(1)).incrementClickCount("abc1234");
    }

    @Test
    void resolve_withUnknownCode_throwsNotFoundAndCountsNothing() {
        when(urlRepository.findByShortCode("nope")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> urlService.resolve("nope"))
                .isInstanceOf(UrlNotFoundException.class);

        verify(urlRepository, never()).incrementClickCount(any());
    }

    @Test
    void resolve_withExpiredLink_throwsExpiredAndCountsNothing() {
        when(urlRepository.findByShortCode("old1234"))
                .thenReturn(Optional.of(urlEntity("old1234", "https://example.com", Instant.now().minusSeconds(60))));

        assertThatThrownBy(() -> urlService.resolve("old1234"))
                .isInstanceOf(UrlExpiredException.class);

        verify(urlRepository, never()).incrementClickCount(any());
    }

    @Test
    void resolve_withFutureExpiry_stillRedirects() {
        when(urlRepository.findByShortCode("new1234"))
                .thenReturn(Optional.of(urlEntity("new1234", "https://example.com", Instant.now().plusSeconds(3600))));

        assertThat(urlService.resolve("new1234")).isEqualTo("https://example.com");
        verify(urlRepository, times(1)).incrementClickCount("new1234");
    }
}
