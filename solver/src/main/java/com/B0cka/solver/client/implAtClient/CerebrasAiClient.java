package com.B0cka.solver.client.implAtClient;

import com.B0cka.solver.client.AiClient;
import com.B0cka.solver.config.AiClientProperties;
import com.B0cka.solver.dto.BatchDto;
import com.B0cka.solver.dto.responseAi.AiApiResponse;
import com.B0cka.solver.ex.AiClientException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.util.Collections;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
@RequiredArgsConstructor
public class CerebrasAiClient implements AiClient {

    private static final String COMPLETIONS_PATH = "/chat/completions";

    private final AiClientProperties properties;
    private final RestTemplate restTemplate;
    private final ObjectMapper jsonMapper;

    @Override
    public List<BatchDto> send(String prompt) {
        log.debug("Sending prompt: length={} chars", prompt.length());

        try {
            String rawResponse = sendWithRetry(prompt);
            return parseResponse(rawResponse);
        } catch (AiClientException e) {
            if (properties.isFallbackOnError()) {
                log.error("AI call failed after retries, fallback enabled: {}", e.getMessage());
                return Collections.emptyList();
            }
            throw e;
        }
    }

    private String sendWithRetry(String prompt) {
        long delayMs = properties.getInitialDelayMs();
        AiClientException lastException = null;

        for (int attempt = 1; attempt <= properties.getMaxRetries() + 1; attempt++) {
            try {
                return doSend(prompt);
            } catch (AiClientException e) {
                lastException = e;
                if (!e.isRetryable() || attempt > properties.getMaxRetries()) {
                    throw e;
                }
                log.warn("AI attempt {}/{} failed (status={}): {}. Retrying in {} ms",
                        attempt, properties.getMaxRetries() + 1,
                        e.getStatusCode(), e.getMessage(), delayMs);
                sleep(delayMs);
                delayMs = Math.min(
                        (long) (delayMs * properties.getBackoffMultiplier()),
                        properties.getMaxDelayMs());
            }
        }
        throw lastException;
    }

    private String doSend(String prompt) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(properties.getApiKey());
        headers.setContentType(MediaType.APPLICATION_JSON);

        Map<String, Object> body = Map.of(
                "model", properties.getModel(),
                "stream", false,
                "messages", List.of(Map.of("role", "user", "content", prompt)),
                "temperature", properties.getTemperature(),
                "max_tokens", properties.getMaxOutputTokens(),
                "top_p", 1,
                "seed", 0,
                "response_format", Map.of("type", "json_object")
        );

        try {
            ResponseEntity<String> response = restTemplate.exchange(
                    properties.getBaseUrl() + COMPLETIONS_PATH,
                    HttpMethod.POST,
                    new HttpEntity<>(body, headers),
                    String.class
            );
            return response.getBody();

        } catch (HttpStatusCodeException e) {
            int code = e.getStatusCode().value();
            String msg = mapErrorMessage(code, e.getResponseBodyAsString());
            log.error("AI API error [{}]: {}", code, msg);
            throw new AiClientException(msg, code, e);

        } catch (ResourceAccessException e) {
            throw new AiClientException("Network error calling AI: " + e.getMessage(), e);
        }
    }

    private List<BatchDto> parseResponse(String rawResponse) {
        if (rawResponse == null || rawResponse.isBlank()) {
            throw new AiClientException("Empty response from AI", 502);
        }
        try {
            AiApiResponse apiResponse = jsonMapper.readValue(rawResponse, AiApiResponse.class);
            if (apiResponse.getChoices() == null || apiResponse.getChoices().isEmpty()) {
                throw new AiClientException("AI response has no choices", 502);
            }
            String content = apiResponse.getChoices().get(0).getMessage().getContent();
            if (content == null || content.isBlank()) {
                throw new AiClientException("AI returned empty content", 502);
            }
            return jsonMapper.readValue(content,
                    jsonMapper.getTypeFactory()
                            .constructCollectionType(List.class, BatchDto.class));
        } catch (JsonProcessingException e) {
            log.error("Failed to parse AI JSON. Raw (first 500): {}",
                    rawResponse.substring(0, Math.min(500, rawResponse.length())));
            throw new AiClientException("Invalid AI JSON: " + e.getOriginalMessage(), e);
        }
    }

    private String mapErrorMessage(int code, String responseBody) {
        return switch (code) {
            case 401, 403 -> "Auth failed: check API key";
            case 429 -> "Rate limit exceeded";
            case 400 -> "Bad request: " + abbreviate(responseBody, 200);
            case 500, 502, 503, 504 -> "Server error " + code;
            default -> "HTTP error " + code + ": " + abbreviate(responseBody, 200);
        };
    }

    private String abbreviate(String s, int n) {
        if (s == null) return "";
        return s.length() <= n ? s : s.substring(0, n) + "...";
    }

    private void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AiClientException("Retry interrupted", e);
        }
    }
}