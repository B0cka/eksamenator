package com.B0cka.solver.client.implAtClient;

import com.B0cka.solver.client.OllamaVisionClient;
import com.B0cka.solver.config.OllamaVisionProperties;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import jakarta.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;

/**
 * Реализация клиента к Ollama Vision API (/api/chat).
 * Отправляет изображение в формате base64, получает текстовый ответ.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OllamaVisionClientImpl implements OllamaVisionClient {

    private static final String CHAT_ENDPOINT = "/api/chat";

    private final OllamaVisionProperties properties;
    private final ObjectMapper jsonMapper;

    private RestTemplate restTemplate;

    @PostConstruct
    void init() {
        this.restTemplate = new RestTemplateBuilder()
                .rootUri(properties.getBaseUrl())
                .setConnectTimeout(Duration.ofSeconds(properties.getConnectTimeoutSec()))
                .setReadTimeout(Duration.ofSeconds(properties.getReadTimeoutSec()))
                .build();
        log.info("OllamaVisionClient initialized: url={}, model={}",
                properties.getBaseUrl(), properties.getModel());
    }

    @Override
    public String transcribe(byte[] imageBytes, String prompt) {
        if (imageBytes == null || imageBytes.length == 0) {
            log.warn("Empty image bytes, skipping");
            return null;
        }

        String base64Image = Base64.getEncoder().encodeToString(imageBytes);

        for (int attempt = 1; attempt <= properties.getMaxRetries() + 1; attempt++) {
            try {
                return doTranscribe(base64Image, prompt);
            } catch (HttpStatusCodeException e) {
                int code = e.getStatusCode().value();
                log.error("Ollama VL error [{}] (attempt {}/{}): {}",
                        code, attempt, properties.getMaxRetries() + 1,
                        truncate(e.getResponseBodyAsString(), 200));
                if (!isRetryable(code) || attempt > properties.getMaxRetries()) {
                    return null;
                }
                sleep(properties.getRetryDelayMs());
            } catch (ResourceAccessException e) {
                log.error("Ollama VL network error (attempt {}/{}): {}",
                        attempt, properties.getMaxRetries() + 1, e.getMessage());
                if (attempt > properties.getMaxRetries()) {
                    return null;
                }
                sleep(properties.getRetryDelayMs());
            } catch (Exception e) {
                log.error("Ollama VL unexpected error (attempt {}/{}): {}",
                        attempt, properties.getMaxRetries() + 1, e.getMessage(), e);
                if (attempt > properties.getMaxRetries()) {
                    return null;
                }
                sleep(properties.getRetryDelayMs());
            }
        }
        return null;
    }

    private String doTranscribe(String base64Image, String prompt) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        Map<String, Object> body = Map.of(
                "model", properties.getModel(),
                "stream", false,
                "messages", List.of(
                        Map.of(
                                "role", "user",
                                "content", prompt,
                                "images", List.of(base64Image)
                        )
                )
        );

        try {
            String jsonBody = jsonMapper.writeValueAsString(body);
            headers.setContentLength(jsonBody.getBytes(StandardCharsets.UTF_8).length);

            long start = System.currentTimeMillis();
            ResponseEntity<String> response = restTemplate.exchange(
                    CHAT_ENDPOINT,
                    HttpMethod.POST,
                    new HttpEntity<>(jsonBody, headers),
                    String.class
            );
            long duration = System.currentTimeMillis() - start;

            log.debug("Ollama VL response: status={}, time={}ms",
                    response.getStatusCode(), duration);

            return parseResponse(response.getBody());

        } catch (Exception e) {
            if (e instanceof HttpStatusCodeException) {
                throw (HttpStatusCodeException) e;
            }
            if (e instanceof ResourceAccessException) {
                throw (ResourceAccessException) e;
            }
            throw new RuntimeException("Failed to call Ollama VL: " + e.getMessage(), e);
        }
    }

    private String parseResponse(String rawResponse) {
        if (rawResponse == null || rawResponse.isBlank()) {
            log.warn("Ollama VL returned empty response");
            return null;
        }
        try {
            OllamaChatResponse parsed = jsonMapper.readValue(rawResponse, OllamaChatResponse.class);
            if (parsed.getMessage() != null && parsed.getMessage().getContent() != null) {
                String content = parsed.getMessage().getContent().trim();
                // Убираем возможные markdown-обёртки, если модель всё-таки добавила
                content = content.replaceAll("^```[a-zA-Z]*\\s*", "")
                        .replaceAll("\\s*```$", "")
                        .trim();
                log.debug("Ollama VL transcription result: {}", truncate(content, 200));
                return content.isBlank() ? null : content;
            }
        } catch (Exception e) {
            log.error("Failed to parse Ollama VL response: {}", e.getMessage());
            log.debug("Raw response: {}", truncate(rawResponse, 500));
        }
        return null;
    }

    private boolean isRetryable(int code) {
        return code == 429 || code >= 500;
    }

    private String truncate(String s, int maxLen) {
        if (s == null) return "null";
        return s.length() <= maxLen ? s : s.substring(0, maxLen) + "...";
    }

    private void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // --- DTO для ответа Ollama ---

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    static class OllamaChatResponse {
        private MessageDto message;

        @Data
        @JsonIgnoreProperties(ignoreUnknown = true)
        static class MessageDto {
            private String role;
            private String content;
        }
    }
}