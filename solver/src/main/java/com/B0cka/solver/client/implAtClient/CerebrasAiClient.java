package com.B0cka.solver.client.implAtClient;

import com.B0cka.solver.client.AiClient;
import com.B0cka.solver.config.AiClientProperties;
import com.B0cka.solver.dto.BatchDto;
import com.B0cka.solver.dto.responseAi.AiApiResponse;
import com.B0cka.solver.ex.AiClientException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
@RequiredArgsConstructor
@ConditionalOnProperty(name = "solver.ai.provider", havingValue = "cerebras", matchIfMissing = true)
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
        // 🔥 Критично для прокси: закрываем соединение и ставим явную длину
        headers.set("Connection", "close");

        // ❌ Убрали response_format (Cerebras/Qwen часто оборачивают ответ из-за него)
        Map<String, Object> body = Map.of(
                "model", properties.getModel(),
                "stream", false,
                "messages", List.of(Map.of("role", "user", "content", prompt)),
                "temperature", properties.getTemperature(),
                "max_tokens", properties.getMaxOutputTokens(),
                "top_p", 1,
                "seed", 0
        );

        try {
            // 🔥 Сериализуем вручную, чтобы точно контролировать байты
            String jsonBody = jsonMapper.writeValueAsString(body);
            headers.setContentLength(jsonBody.getBytes(StandardCharsets.UTF_8).length);

            ResponseEntity<String> response = restTemplate.exchange(
                    properties.getBaseUrl() + COMPLETIONS_PATH,
                    HttpMethod.POST,
                    new HttpEntity<>(jsonBody, headers),
                    String.class
            );
            return response.getBody();

        } catch (JsonProcessingException e) {
            throw new AiClientException("Failed to serialize request body", e);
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
            // 🔥 Гибкий парсер вместо прямого readValue
            return parseBatchList(content);
        } catch (JsonProcessingException e) {
            log.error("Failed to parse AI JSON. Raw (first 800): {}",
                    rawResponse.substring(0, Math.min(800, rawResponse.length())));
            throw new AiClientException("Invalid AI JSON: " + e.getOriginalMessage(), e);
        }
    }

    // 🔥 Новый метод: вытаскивает массив из любой обёртки и чистит markdown
    private List<BatchDto> parseBatchList(String content) throws JsonProcessingException {
        // Убираем markdown-блоки если AI их добавил
        content = content.replaceAll("```json", "").replaceAll("```", "").trim();

        JsonNode node = jsonMapper.readTree(content);

        // 1. Прямой массив [...]
        if (node.isArray()) {
            return jsonMapper.convertValue(node,
                    jsonMapper.getTypeFactory().constructCollectionType(List.class, BatchDto.class));
        }

        // 2. Объект-обёртка {"result": [...]} или {"data": [...]}
        if (node.isObject()) {
            String[] commonKeys = {"result", "data", "answers", "tasks", "items"};
            for (String key : commonKeys) {
                JsonNode field = node.get(key);
                if (field != null && field.isArray()) {
                    return jsonMapper.convertValue(field,
                            jsonMapper.getTypeFactory().constructCollectionType(List.class, BatchDto.class));
                }
            }
            // Фоллбэк: берём первый найденный массив в объекте
            for (JsonNode field : node) {
                if (field.isArray()) {
                    return jsonMapper.convertValue(field,
                            jsonMapper.getTypeFactory().constructCollectionType(List.class, BatchDto.class));
                }
            }
        }

        throw new AiClientException("Cannot extract BatchDto list. AI structure not recognized.", 502);
    }

    private String mapErrorMessage(int code, String responseBody) {
        return switch (code) {
            case 401, 403 -> "Auth failed: check API key";
            case 429 -> "Rate limit exceeded";
            case 400 -> "Bad request: " + abbreviate(responseBody, 200);
            case 411 -> "Proxy requires explicit Content-Length (fixed in code)";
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