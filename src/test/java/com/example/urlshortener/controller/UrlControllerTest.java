package com.example.urlshortener.controller;

import com.example.urlshortener.dto.UrlRequest;
import com.example.urlshortener.entity.Url;
import com.example.urlshortener.exception.AliasAlreadyExistsException;
import com.example.urlshortener.exception.InvalidUrlException;
import com.example.urlshortener.exception.UrlExpiredException;
import com.example.urlshortener.exception.UrlNotFoundException;
import com.example.urlshortener.mapper.UrlMapper;
import com.example.urlshortener.service.UrlService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
// Spring Boot 4 package. On Spring Boot 3 use:
// org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
        controllers = {UrlController.class, RedirectController.class},
        properties = "app.base-url=http://localhost:8080")
@Import(UrlMapper.class)
public class UrlControllerTest {

    private static final String CREATE = "/api/v1/urls";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UrlService urlService;

    // ---------- POST /api/v1/urls ----------

    @Test
    void create_withValidRequest_returns201AndShortUrl() throws Exception {
        Url saved = new Url();
        saved.setShortCode("abc1234");
        saved.setOriginalUrl("https://example.com");
        when(urlService.createShortUrl(any(UrlRequest.class))).thenReturn(saved);

        mockMvc.perform(post(CREATE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://example.com\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.shortCode").value("abc1234"))
                .andExpect(jsonPath("$.shortUrl").value("http://localhost:8080/abc1234"))
                .andExpect(jsonPath("$.originalUrl").value("https://example.com"));
    }

    @Test
    void create_withBlankUrl_returns400WithFieldError() throws Exception {
        mockMvc.perform(post(CREATE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.errors.url").exists());
    }

    @Test
    void create_withTooShortAlias_returns400WithFieldError() throws Exception {
        mockMvc.perform(post(CREATE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://example.com\",\"alias\":\"ab\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.alias").exists());
    }

    @Test
    void create_withPastExpiry_returns400WithFieldError() throws Exception {
        mockMvc.perform(post(CREATE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://example.com\",\"expiresAt\":\"2020-01-01T00:00:00Z\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.expiresAt").exists());
    }

    @Test
    void create_withBrokenJson_returns400() throws Exception {
        mockMvc.perform(post(CREATE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"url\": "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void create_withEmptyBody_returns400() throws Exception {
        mockMvc.perform(post(CREATE).contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest());
    }

    @Test
    void create_whenServiceRejectsUrl_returns400WithMessage() throws Exception {
        when(urlService.createShortUrl(any(UrlRequest.class)))
                .thenThrow(new InvalidUrlException("Only http and https URLs are allowed"));

        mockMvc.perform(post(CREATE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"ftp://example.com\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Only http and https URLs are allowed"));
    }

    @Test
    void create_whenAliasIsTaken_returns409() throws Exception {
        when(urlService.createShortUrl(any(UrlRequest.class)))
                .thenThrow(new AliasAlreadyExistsException("mylink"));

        mockMvc.perform(post(CREATE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://example.com\",\"alias\":\"mylink\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.title").value("Conflict"));
    }

    @Test
    void create_withWrongContentType_returns415() throws Exception {
        mockMvc.perform(post(CREATE)
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("https://example.com"))
                .andExpect(status().isUnsupportedMediaType());
    }

    @Test
    void create_whenUnexpectedErrorOccurs_returns500WithoutLeakingDetails() throws Exception {
        when(urlService.createShortUrl(any(UrlRequest.class)))
                .thenThrow(new RuntimeException("jdbc password is hunter2"));

        mockMvc.perform(post(CREATE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://example.com\"}"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.detail").value("An unexpected error occurred"));
    }

    @Test
    void createEndpoint_withGetMethod_returns405() throws Exception {
        mockMvc.perform(get(CREATE))
                .andExpect(status().isMethodNotAllowed());
    }

    // ---------- GET /{code} ----------

    @Test
    void redirect_withValidCode_returns302WithLocationHeader() throws Exception {
        when(urlService.resolve("abc1234")).thenReturn("https://example.com/page");

        mockMvc.perform(get("/abc1234"))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", "https://example.com/page"))
                .andExpect(header().string("Cache-Control", "no-store"));
    }

    @Test
    void redirect_withUnknownCode_returns404() throws Exception {
        when(urlService.resolve("nope1234")).thenThrow(new UrlNotFoundException("nope1234"));

        mockMvc.perform(get("/nope1234"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void redirect_withExpiredCode_returns410() throws Exception {
        when(urlService.resolve("old1234")).thenThrow(new UrlExpiredException("old1234"));

        mockMvc.perform(get("/old1234"))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.status").value(410));
    }

    @Test
    void unknownPath_returns404NotA500() throws Exception {
        mockMvc.perform(get("/some/unknown/path"))
                .andExpect(status().isNotFound());
    }
}
