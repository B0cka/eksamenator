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
import java.util.*;

@Service
@Slf4j
@RequiredArgsConstructor
@ConditionalOnProperty(name = "solver.ai.provider",
        havingValue = "openai-compat", matchIfMissing = true)
public class OpenAiCompatibleClient implements AiClient {

    // ✅ Модели, поддерживающие reasoning
    private static final Set<String> REASONING_MODELS = Set.of(
            "deepseek-reasoner", "deepseek-r1",
            "deepseek-reasoner-search", "deepseek-r1-search",
            "deepseek-v4-pro",
            "o1", "o1-mini", "o1-preview",
            "o3-mini", "o4-mini",
            "qwen-max-thinking", "qwq-plus"
    );

    private static final String KEY_MASK = "***";

    private final AiClientProperties properties;
    private final RestTemplate restTemplate;
    private final ObjectMapper jsonMapper;

    @Override
    public List<BatchDto> send(String prompt) {
        log.info("🚀 OpenAI-compat Request START: provider={}, model={}, promptLength={}",
                properties.getProvider(), properties.getModel(), prompt.length());
        log.debug("Prompt preview: {}", truncate(prompt, 200));

        try {
            String rawResponse = sendWithRetry(prompt);
            List<BatchDto> result = parseResponse(rawResponse);
            log.info("✅ Request SUCCESS: got {} batches", result.size());
            return result;
        } catch (AiClientException e) {
            log.error("❌ Request FAILED: {}", e.getMessage(), e);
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
                log.debug("📡 Attempt {}/{}", attempt, properties.getMaxRetries() + 1);
                return doSend(prompt);
            } catch (AiClientException e) {
                lastException = e;
                if (!e.isRetryable() || attempt > properties.getMaxRetries()) {
                    log.error("🛑 Attempt {}/{} failed: {}",
                            attempt, properties.getMaxRetries() + 1, e.getMessage());
                    throw e;
                }
                log.warn("⚠️ Attempt {}/{} failed. Retrying in {} ms",
                        attempt, properties.getMaxRetries() + 1, delayMs);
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

        Map<String, Object> body = buildRequestBody(prompt);

        try {
            String jsonBody = jsonMapper.writeValueAsString(body);
            headers.setContentLength(jsonBody.getBytes(StandardCharsets.UTF_8).length);

            // ✅ Эндпоинт из конфига (по умолчанию /v1/chat/completions)
            String url = properties.getBaseUrl() +
                    (properties.getEndpoint() != null ? properties.getEndpoint() : "/v1/chat/completions");

            log.info("📤 Sending to: {} (model={})", url, properties.getModel());
            log.debug("Headers: Content-Type={}, Content-Length={}, Auth={}",
                    headers.getContentType(),
                    headers.getContentLength(),
                    maskApiKey(properties.getApiKey()));

            long start = System.currentTimeMillis();
            ResponseEntity<String> response = restTemplate.exchange(
                    url,
                    HttpMethod.POST,
                    new HttpEntity<>(jsonBody, headers),
                    String.class
            );
            long duration = System.currentTimeMillis() - start;

            log.info("📥 Received: status={}, time={}ms",
                    response.getStatusCode(), duration);

            return response.getBody();

        } catch (JsonProcessingException e) {
            log.error("💥 Failed to serialize request body", e);
            throw new AiClientException("Failed to serialize request body", e);
        } catch (HttpStatusCodeException e) {
            int code = e.getStatusCode().value();
            String responseBody = e.getResponseBodyAsString();
            log.error("💥 HTTP Error [{}]: bodyPreview={}",
                    code, truncate(responseBody, 300));
            throw new AiClientException(mapErrorMessage(code, responseBody), code, e);
        } catch (ResourceAccessException e) {
            log.error("💥 Network error: {}", e.getMessage(), e);
            throw new AiClientException("Network error: " + e.getMessage(), e);
        }
    }

    // ✅ Адаптивное построение body
    private Map<String, Object> buildRequestBody(String prompt) {
        String model = properties.getModel();
        boolean isReasoningModel = REASONING_MODELS.contains(model);

        Map<String, Object> body = new HashMap<>();
        body.put("model", model);
        body.put("stream", false);
        body.put("messages", List.of(Map.of("role", "user", "content", prompt)));
        body.put("max_tokens", properties.getMaxOutputTokens());

        if (isReasoningModel) {
            // ✅ Для reasoning-моделей: thinking + reasoning_effort
            body.put("thinking", Map.of("type", "enabled"));
            body.put("reasoning_effort", "high");
            // temperature для reasoning-моделей DeepSeek не поддерживается
            log.debug("🧠 Using REASONING mode for model: {}", model);
        } else {
            // ✅ Для обычных моделей: temperature
            body.put("temperature", properties.getTemperature());
            body.put("top_p", 1);
            log.debug("💬 Using STANDARD mode for model: {}", model);
        }

        return body;
    }

    private List<BatchDto> parseResponse(String rawResponse) {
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

            AiApiResponse.Message message = apiResponse.getChoices().get(0).getMessage();
            String content = message.getContent();
            String reasoning = message.getReasoningContent();

            // ✅ Логируем reasoning отдельно (это "мысли вслух")
            if (reasoning != null && !reasoning.isBlank()) {
                log.debug("🧠 AI REASONING (first 1500 chars):\n{}",
                        truncate(reasoning, 1500));
            }

            log.info("🔎 AI FINAL ANSWER (first 2000 chars):\n{}",
                    truncate(content, 2000));

            if (content == null || content.isBlank()) {
                log.error("❌ AI returned empty content");
                throw new AiClientException("AI returned empty content", 502);
            }

            return parseBatchList(content);

        } catch (JsonProcessingException e) {
            log.error("💥 Failed to parse AI JSON. Raw preview: {}",
                    truncate(rawResponse, 800));
            throw new AiClientException("Invalid AI JSON: " + e.getOriginalMessage(), e);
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
            throw new AiClientException("Invalid JSON block", 502);
        }

        if (!jsonContent.startsWith("[")) {
            jsonContent = "[" + jsonContent + "]";
        }

        JsonNode node = jsonMapper.readTree(jsonContent);
        return jsonMapper.convertValue(node,
                jsonMapper.getTypeFactory().constructCollectionType(List.class, BatchDto.class));
    }

    private String extractJsonFromMarkdownBlock(String content) {
        if (content == null || content.isBlank()) {
            return null;
        }

        // 1. Ищем паттерн: ```json ... ```
        java.util.regex.Pattern pattern = java.util.regex.Pattern.compile(
                "```json\\s*([\\s\\S]*?)\\s*```",
                java.util.regex.Pattern.CASE_INSENSITIVE
        );

        java.util.regex.Matcher matcher = pattern.matcher(content);
        if (matcher.find()) {
            log.debug("✅ Found JSON in ```json block");
            return matcher.group(1).trim();
        }

        // 2. Фоллбек: ищем просто ``` ... ``` (без слова json)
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

        // 3. ✅ FALLBACK: Если markdown-блоков нет, но контент похож на raw JSON
        String trimmed = content.trim();

        // 3a. Проверяем, начинается ли с [ или { и заканчивается корректно
        if ((trimmed.startsWith("[") && trimmed.endsWith("]")) ||
                (trimmed.startsWith("{") && trimmed.endsWith("}"))) {
            log.warn("⚠️ No markdown block found, but content is valid-looking raw JSON - using directly");
            return trimmed;
        }

        // 3b. Ищем JSON внутри смешанного контента (если модель добавила пояснения)
        int firstBracket = Math.min(
                trimmed.indexOf('[') >= 0 ? trimmed.indexOf('[') : Integer.MAX_VALUE,
                trimmed.indexOf('{') >= 0 ? trimmed.indexOf('{') : Integer.MAX_VALUE
        );

        if (firstBracket != Integer.MAX_VALUE) {
            // Ищем парную закрывающую скобку (с учётом вложенности)
            char openBracket = trimmed.charAt(firstBracket);
            char closeBracket = (openBracket == '[') ? ']' : '}';

            int depth = 0;
            int lastBracket = -1;
            boolean inString = false;
            boolean escaped = false;

            for (int i = firstBracket; i < trimmed.length(); i++) {
                char c = trimmed.charAt(i);

                if (escaped) {
                    escaped = false;
                    continue;
                }

                if (c == '\\' && inString) {
                    escaped = true;
                    continue;
                }

                if (c == '"') {
                    inString = !inString;
                    continue;
                }

                if (!inString) {
                    if (c == openBracket) depth++;
                    else if (c == closeBracket) {
                        depth--;
                        if (depth == 0) {
                            lastBracket = i;
                            break;
                        }
                    }
                }
            }

            if (lastBracket > firstBracket) {
                String extracted = trimmed.substring(firstBracket, lastBracket + 1);
                log.warn("⚠️ Extracted JSON from mixed content (positions {}-{})", firstBracket, lastBracket);
                return extracted;
            }
        }

        log.warn("❌ Could not extract JSON from content: {}", truncate(content, 200));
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
            case 401, 403 -> "Auth failed: check API key";
            case 404 -> "Endpoint not found. Check base-url + endpoint in config";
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