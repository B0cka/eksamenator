package com.B0cka.solver.client.implAtClient;

import com.B0cka.solver.client.aiClient;
import com.B0cka.solver.dto.BatchDto;
import com.B0cka.solver.dto.responseAi.AiApiResponse;
import com.B0cka.solver.entity.AiClientProperties;
import com.B0cka.solver.ex.AiClientException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.Collections;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
@RequiredArgsConstructor
public class aiClientImpl implements aiClient {

    private final AiClientProperties properties;
    private final RestTemplate restTemplate;
    private final ObjectMapper jsonMapper;

    @Override
    public List<BatchDto> send(String prompt) {
        try {
            log.info("Prompt length: {} chars", prompt.length());
            log.info("First 200 chars: {}", prompt.substring(0, Math.min(200, prompt.length())));

            String rawResponse = doSend(prompt, properties.getDefaultModel());

            AiApiResponse apiResponse = jsonMapper.readValue(rawResponse, AiApiResponse.class);

            String content = apiResponse.getChoices().get(0).getMessage().getContent();

            return jsonMapper.readValue(content,
                    jsonMapper.getTypeFactory().constructCollectionType(List.class, BatchDto.class));

        } catch (Exception e) {
            log.error("Failed to send prompt or parse response", e);
            return Collections.emptyList();
        }
    }

    private String doSend(String prompt, String modelName) {
        var headers = new HttpHeaders();
        headers.setBearerAuth(properties.getApiKey());
        headers.setContentType(MediaType.APPLICATION_JSON);

        var body = Map.of(
                "model", modelName,
                "stream", false,
                "messages", List.of(Map.of("role", "user", "content", prompt)),
                "temperature", 0.1,
                "max_tokens", -1,
                "seed", 0,
                "top_p", 1,
                "response_format", Map.of("type", "json_object")
        );

        var entity = new HttpEntity<>(body, headers);

        var response = restTemplate.exchange(
                properties.getBaseUrl() + "/chat/completions",
                HttpMethod.POST,
                entity,
                String.class
        );

        if (!response.getStatusCode().is2xxSuccessful()) {
            int code = response.getStatusCode().value();
            String errorMsg = switch (code) {
                case 401, 403 -> "Auth failed: check API key";
                case 429 -> "Rate limit exceeded";
                case 400 -> "Bad request: check prompt format";
                case 500, 502, 503 -> "Server error: " + code;
                default -> "HTTP error: " + code;
            };
            log.error("AI API error [{}]: {}", code, errorMsg);
            throw new AiClientException(errorMsg, code);
        }

        return response.getBody();
    }
}
