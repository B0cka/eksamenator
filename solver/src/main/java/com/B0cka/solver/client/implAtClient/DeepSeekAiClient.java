package com.B0cka.solver.client.implAtClient;

import com.B0cka.solver.client.AiClient;
import com.B0cka.solver.config.AiClientProperties;
import com.B0cka.solver.dto.BatchDto;
import com.B0cka.solver.ex.AiClientException;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
@RequiredArgsConstructor
@ConditionalOnProperty(name = "solver.ai.provider", havingValue = "deepseek")
public class DeepSeekAiClient implements AiClient {

    private static final String COMPLETIONS_PATH = "/chat/completions"; // ✅ Исправлено
    private static final String KEY_MASK = "***";

    private final AiClientProperties properties;
    private final RestTemplate restTemplate;
    private final ObjectMapper jsonMapper;

    @Override
    public List<BatchDto> send(String prompt) {
        log.info("🚀 DeepSeek Request START: model={}, promptLength={}",
                properties.getModel(), prompt.length());
        log.debug("Prompt preview: {}", truncate(prompt, 200));

        try {
            String rawResponse = sendWithRetry(prompt);
            List<BatchDto> result = parseResponse(rawResponse);
            log.info("✅ DeepSeek Request SUCCESS: got {} batches", result.size());
            return result;
        } catch (AiClientException e) {
            log.error("❌ DeepSeek Request FAILED: {}", e.getMessage(), e);
            if (properties.isFallbackOnError()) {
                log.warn("🔄 Fallback enabled: returning empty list");
                return List.of();
            }
            throw e;
        }
    }

    private String sendWithRetry(String prompt) {
        long delayMs = properties.getInitialDelayMs();
        AiClientException lastException = null;

        for (int attempt = 1; attempt <= properties.getMaxRetries() + 1; attempt++) {
            try {
                log.debug("📡 DeepSeek Attempt {}/{}", attempt, properties.getMaxRetries() + 1);
                return doSend(prompt);
            } catch (AiClientException e) {
                lastException = e;
                if (!e.isRetryable() || attempt > properties.getMaxRetries()) {
                    log.error("🛑 DeepSeek Attempt {}/{} failed (non-retryable): {}",
                            attempt, properties.getMaxRetries() + 1, e.getMessage());
                    throw e;
                }
                log.warn("⚠️ DeepSeek Attempt {}/{} failed (status={}): {}. Retrying in {} ms",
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
        if (properties.getApiKey() != null && !properties.getApiKey().isBlank()) {
            headers.setBearerAuth(properties.getApiKey());
        }
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("Connection", "close");

        // ✅ Правильная структура body согласно документации DeepSeek
        Map<String, Object> body = Map.of(
                "model", properties.getModel(),
                "stream", false,
                "messages", List.of(Map.of("role", "user", "content", prompt)),
                "temperature", properties.getTemperature(),
                "max_tokens", properties.getMaxOutputTokens(),
                "thinking", Map.of("type", "enabled"), // ✅ Вместо "think": true
                "reasoning_effort", "high" // ✅ Новый параметр
        );

        try {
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
            throw new AiClientException("Network error calling DeepSeek: " + e.getMessage(), e);
        }
    }

    private List<BatchDto> parseResponse(String rawResponse) {
        log.debug("🔍 Parsing DeepSeek response: length={}",
                rawResponse != null ? rawResponse.length() : 0);

        if (rawResponse == null || rawResponse.isBlank()) {
            log.error("❌ Empty response from DeepSeek");
            throw new AiClientException("Empty response from DeepSeek", 502);
        }

        try {
            var apiResponse = jsonMapper.readValue(rawResponse, DeepSeekApiResponse.class);

            if (apiResponse.getChoices() == null || apiResponse.getChoices().isEmpty()) {
                log.error("❌ DeepSeek response has no choices");
                throw new AiClientException("DeepSeek response has no choices", 502);
            }

            String content = apiResponse.getChoices().get(0).getMessage().getContent();

            log.info("🔎 DeepSeek RESPONSE (first 2000 chars):\n{}",
                    truncate(content, 2000));

            if (content == null || content.isBlank()) {
                log.error("❌ DeepSeek returned empty content");
                throw new AiClientException("DeepSeek returned empty content", 502);
            }

            return parseBatchList(content);

        } catch (JsonProcessingException e) {
            log.error("💥 Failed to parse DeepSeek JSON. Raw preview: {}",
                    truncate(rawResponse, 800));
            throw new AiClientException("Invalid DeepSeek JSON: " + e.getOriginalMessage(), e);
        }
    }

    private List<BatchDto> parseBatchList(String content) throws JsonProcessingException {
        String jsonContent = extractJsonFromMarkdownBlock(content);

        if (jsonContent == null || jsonContent.isBlank()) {
            log.error("❌ No JSON found in markdown block");
            throw new AiClientException("No JSON found in markdown block. Content preview: " +
                    truncate(content, 500), 502);
        }

        jsonContent = jsonContent.trim();
        if (!jsonContent.startsWith("[") && !jsonContent.startsWith("{")) {
            log.error("❌ JSON block doesn't start with [ or {: {}",
                    truncate(jsonContent, 100));
            throw new AiClientException("Invalid JSON block: must start with [ or {", 502);
        }

        if (!jsonContent.startsWith("[")) {
            jsonContent = "[" + jsonContent + "]";
        }

        JsonNode node = jsonMapper.readTree(jsonContent);
        return jsonMapper.convertValue(node,
                jsonMapper.getTypeFactory().constructCollectionType(List.class, BatchDto.class));
    }

    private String extractJsonFromMarkdownBlock(String content) {
        java.util.regex.Pattern pattern = java.util.regex.Pattern.compile(
                "```json\\s*([\\s\\S]*?)\\s*```",
                java.util.regex.Pattern.CASE_INSENSITIVE
        );

        java.util.regex.Matcher matcher = pattern.matcher(content);
        if (matcher.find()) {
            return matcher.group(1).trim();
        }

        java.util.regex.Pattern fallbackPattern = java.util.regex.Pattern.compile(
                "```\\s*([\\s\\S]*?)\\s*```",
                java.util.regex.Pattern.CASE_INSENSITIVE
        );

        java.util.regex.Matcher fallbackMatcher = fallbackPattern.matcher(content);
        if (fallbackMatcher.find()) {
            String candidate = fallbackMatcher.group(1).trim();
            if (candidate.startsWith("[") || candidate.startsWith("{")) {
                log.warn("⚠️ Found JSON in generic markdown block (no 'json' tag)");
                return candidate;
            }
        }

        return null;
    }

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

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class DeepSeekApiResponse {
        private List<Choice> choices;

        @Data
        @JsonIgnoreProperties(ignoreUnknown = true)
        public static class Choice {
            private Message message;
        }

        @Data
        @JsonIgnoreProperties(ignoreUnknown = true)
        public static class Message {
            private String content;
        }
    }
}