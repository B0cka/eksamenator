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
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
@RequiredArgsConstructor
@ConditionalOnProperty(name = "solver.ai.provider", havingValue = "qwen")
public class QwenAiClient implements AiClient {

    private static final String COMPLETIONS_PATH = "/api/chat/completions";
    private static final String KEY_MASK = "***";

    private final AiClientProperties properties;
    private final RestTemplate restTemplate;
    private final ObjectMapper jsonMapper;

    @Override
    public List<BatchDto> send(String prompt) {
        log.info("🚀 AI Request START: provider={}, model={}, promptLength={}",
                properties.getProvider(), properties.getModel(), prompt.length());
        log.debug("Prompt preview: {}", truncate(prompt, 200));

        try {
            String rawResponse = sendWithRetry(prompt);
            List<BatchDto> result = parseResponse(rawResponse);
            log.info("✅ AI Request SUCCESS: got {} batches", result.size());
            return result;
        } catch (AiClientException e) {
            log.error("❌ AI Request FAILED: {}", e.getMessage(), e);
            if (properties.isFallbackOnError()) {
                log.warn("🔄 Fallback enabled: returning empty list");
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
                log.debug("📡 AI Attempt {}/{}", attempt, properties.getMaxRetries() + 1);
                return doSend(prompt);
            } catch (AiClientException e) {
                lastException = e;
                if (!e.isRetryable() || attempt > properties.getMaxRetries()) {
                    log.error("🛑 AI Attempt {}/{} failed (non-retryable): {}",
                            attempt, properties.getMaxRetries() + 1, e.getMessage());
                    throw e;
                }
                log.warn("⚠️ AI Attempt {}/{} failed (status={}): {}. Retrying in {} ms",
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
        // 🔥 FreeQwenApi не требует ключ, но оставляем для совместимости
        if (properties.getApiKey() != null && !properties.getApiKey().isBlank()) {
            headers.setBearerAuth(properties.getApiKey());
        }
        headers.setContentType(MediaType.APPLICATION_JSON);
        // 🔥 Критично для прокси: закрываем соединение
        headers.set("Connection", "close");

        Map<String, Object> body = Map.of(
                "model", properties.getModel(),
                "stream", false,
                "messages", List.of(Map.of("role", "user", "content", prompt)),
                "temperature", properties.getTemperature(),
                "max_tokens", properties.getMaxOutputTokens(),
                "top_p", 1,
                "seed", 0
                // ❌ response_format убран — Qwen часто оборачивает ответ
        );

        try {
            // 🔥 Сериализуем вручную для точного контроля
            String jsonBody = jsonMapper.writeValueAsString(body);
            headers.setContentLength(jsonBody.getBytes(StandardCharsets.UTF_8).length);

            String url = properties.getBaseUrl() + COMPLETIONS_PATH;

            log.debug("📤 Sending to: {}", url);
            log.debug("Headers: Content-Type={}, Content-Length={}, Auth={}",
                    headers.getContentType(),
                    headers.getContentLength(),
                    maskApiKey(properties.getApiKey()));
            log.trace("Request body: {}", jsonBody);

            long start = System.currentTimeMillis();
            ResponseEntity<String> response = restTemplate.exchange(
                    url,
                    HttpMethod.POST,
                    new HttpEntity<>(jsonBody, headers),
                    String.class
            );
            long duration = System.currentTimeMillis() - start;

            log.debug("📥 Received: status={}, time={}ms",
                    response.getStatusCode(), duration);
            log.trace("Raw response: {}", truncate(response.getBody(), 500));

            return response.getBody();

        } catch (JsonProcessingException e) {
            log.error("💥 Failed to serialize request body", e);
            throw new AiClientException("Failed to serialize request body", e);
        } catch (HttpStatusCodeException e) {
            int code = e.getStatusCode().value();
            String responseBody = e.getResponseBodyAsString();
            log.error("💥 HTTP Error [{}]: bodyPreview={}",
                    code, truncate(responseBody, 300));
            String msg = mapErrorMessage(code, responseBody);
            throw new AiClientException(msg, code, e);
        } catch (ResourceAccessException e) {
            log.error("💥 Network error: {}", e.getMessage(), e);
            throw new AiClientException("Network error calling AI: " + e.getMessage(), e);
        }
    }

    private List<BatchDto> parseResponse(String rawResponse) {
        log.debug("🔍 Parsing AI response: length={}",
                rawResponse != null ? rawResponse.length() : 0);

        if (rawResponse == null || rawResponse.isBlank()) {
            log.error("❌ Empty response from AI");
            throw new AiClientException("Empty response from AI", 502);
        }

        try {
            AiApiResponse apiResponse = jsonMapper.readValue(rawResponse, AiApiResponse.class);
            log.debug("Parsed ApiApiResponse: choices={}",
                    apiResponse.getChoices() != null ? apiResponse.getChoices().size() : 0);

            if (apiResponse.getChoices() == null || apiResponse.getChoices().isEmpty()) {
                log.error("❌ AI response has no choices");
                throw new AiClientException("AI response has no choices", 502);
            }

            String content = apiResponse.getChoices().get(0).getMessage().getContent();

            log.info("🔎 FULL AI RESPONSE (first 2000 chars):\n{}",
                    content);

            log.debug("Extracted content: length={}, preview={}",
                    content != null ? content.length() : 0,
                    truncate(content, 150));

            if (content == null || content.isBlank()) {
                log.error("❌ AI returned empty content");
                throw new AiClientException("AI returned empty content", 502);
            }

            return parseBatchList(content);

        } catch (JsonProcessingException e) {
            log.error("💥 Failed to parse AI JSON. Raw preview: {}",
                    truncate(rawResponse, 800));
            log.error("Parse error details: {}", e.getOriginalMessage());
            throw new AiClientException("Invalid AI JSON: " + e.getOriginalMessage(), e);
        }
    }

    private List<BatchDto> parseBatchList(String content) throws JsonProcessingException {
        // 1. Сначала ищем JSON-массив [...] (с учётом вложенности)
        String jsonArray = extractJsonArray(content);

        if (jsonArray != null) {
            log.debug("✅ Found JSON array, length={}", jsonArray.length());
            JsonNode node = jsonMapper.readTree(jsonArray);
            return jsonMapper.convertValue(node,
                    jsonMapper.getTypeFactory().constructCollectionType(List.class, BatchDto.class));
        }

        // 2. Фоллбек: ищем отдельные объекты {...}
        log.debug("⚠️ JSON array not found, trying to extract individual objects");
        List<String> jsonObjects = extractJsonObjects(content);

        if (jsonObjects.isEmpty()) {
            throw new AiClientException("No valid JSON objects found in AI response", 502);
        }

        String fallbackArray = "[" + String.join(",", jsonObjects) + "]";
        JsonNode node = jsonMapper.readTree(fallbackArray);
        return jsonMapper.convertValue(node,
                jsonMapper.getTypeFactory().constructCollectionType(List.class, BatchDto.class));
    }

    // 🔥 Извлекает JSON-массив [...] с учётом вложенности и строк
    private String extractJsonArray(String content) {
        int depth = 0;
        int start = -1;
        boolean inString = false;
        boolean escaped = false;

        for (int i = 0; i < content.length(); i++) {
            char c = content.charAt(i);

            if (escaped) {
                escaped = false;
                continue;
            }

            if (c == '\\') {
                escaped = true;
                continue;
            }

            if (c == '"') {
                inString = !inString;
                continue;
            }

            if (inString) {
                continue;
            }

            if (c == '[') {
                if (depth == 0) start = i;
                depth++;
            } else if (c == ']') {
                depth--;
                if (depth == 0 && start != -1) {
                    return content.substring(start, i + 1).trim();
                }
            }
        }

        return null; // Массив не найден
    }

    // 🔥 Извлекает отдельные JSON-объекты {...} с учётом строк
    private List<String> extractJsonObjects(String content) {
        List<String> objects = new ArrayList<>();
        int depth = 0;
        int start = -1;
        boolean inString = false;
        boolean escaped = false;

        for (int i = 0; i < content.length(); i++) {
            char c = content.charAt(i);

            if (escaped) {
                escaped = false;
                continue;
            }

            if (c == '\\') {
                escaped = true;
                continue;
            }

            if (c == '"') {
                inString = !inString;
                continue;
            }

            if (inString) {
                continue;
            }

            if (c == '{') {
                if (depth == 0) start = i;
                depth++;
            } else if (c == '}') {
                depth--;
                if (depth == 0 && start != -1) {
                    String candidate = content.substring(start, i + 1).trim();
                    // Валидация: проверяем, что это похоже на BatchDto
                    if (candidate.contains("\"externalId\"") || candidate.contains("\"taskType\"")) {
                        objects.add(candidate);
                    }
                    start = -1;
                }
            }
        }

        return objects;
    }

    // 🔥 Вспомогательные методы
    private String maskApiKey(String key) {
        if (key == null || key.length() < 8) return KEY_MASK;
        return KEY_MASK + key.substring(key.length() - 4);
    }

    private String truncate(String s, int maxLen) {
        if (s == null) return "null";
        if (s.length() <= maxLen) return s;
        return s.substring(0, maxLen) + "...[" + (s.length() - maxLen) + " more chars]";
    }

    private String mapErrorMessage(int code, String responseBody) {
        return switch (code) {
            case 401, 403 -> "Auth failed: check API key (masked: " + maskApiKey(properties.getApiKey()) + ")";
            case 429 -> "Rate limit exceeded";
            case 400 -> "Bad request: " + abbreviate(responseBody, 200);
            case 411 -> "Proxy requires explicit Content-Length";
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
            log.warn("⚠️ Retry sleep interrupted", e);
            throw new AiClientException("Retry interrupted", e);
        }
    }
}