package com.B0cka.solver.client.implAtClient;

import com.B0cka.solver.client.AiClient;
import com.B0cka.solver.dto.BatchDto;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

@Service
@Slf4j
@ConditionalOnProperty(name = "solver.ai.provider", havingValue = "mock")
public class MockAiClient implements AiClient {

    private final Random random = new Random();

    @Override
    public List<BatchDto> send(String prompt) {
        log.info("🎭 MOCK MODE: Intercepted AI request, prompt length={}", prompt.length());

        // Имитируем задержку
        try {
            Thread.sleep(500 + random.nextInt(1500));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        // Парсим prompt, чтобы извлечь задания
        List<BatchDto> mockResponses = generateMockResponses(prompt);

        log.info("🎭 MOCK MODE: Returning {} mock responses", mockResponses.size());
        return mockResponses;
    }

    private List<BatchDto> generateMockResponses(String prompt) {
        List<BatchDto> responses = new ArrayList<>();

        // Ищем паттерн ### TASK N: и извлекаем externalId
        String[] lines = prompt.split("\n");
        for (int i = 0; i < lines.length; i++) {
            if (lines[i].startsWith("### TASK")) {
                // Следующая строка должна содержать JSON с externalId
                if (i + 1 < lines.length) {
                    String jsonLine = lines[i + 1];
                    String externalId = extractExternalId(jsonLine);

                    if (externalId != null) {
                        responses.add(BatchDto.builder()
                                .externalId(externalId)
                                .taskType("12") // Мокаем тип задания
                                .answer("2345") // Мокаем ответ
                                .solutionHtml("<p>Mock решение для задания " + externalId + "</p>")
                                .build());
                    }
                }
            }
        }

        return responses;
    }

    private String extractExternalId(String json) {
        // Простой парсер для извлечения externalId из JSON
        int start = json.indexOf("\"externalId\"");
        if (start == -1) return null;

        start = json.indexOf(":", start);
        if (start == -1) return null;

        int quoteStart = json.indexOf("\"", start);
        if (quoteStart == -1) return null;

        int quoteEnd = json.indexOf("\"", quoteStart + 1);
        if (quoteEnd == -1) return null;

        return json.substring(quoteStart + 1, quoteEnd);
    }
}