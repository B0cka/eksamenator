package com.B0cka;

import com.google.gson.Gson;
import com.google.gson.JsonObject;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

public class OllamaSolver {

    // Твоя модель
    private static final String MODEL = "yandex/YandexGPT-5-Lite-8B-instruct-GGUF:latest";
    private static final String OLLAMA_URL = "http://localhost:11434/api/generate";

    private static final Gson gson = new Gson();
    private static final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(45)) // Чуть увеличил тайм-аут
            .build();

    public static String solve(FipiParserFinalBoss.TaskType type, String questionText) {
        try {
            String instruction = "Ты эксперт ЕГЭ. Твоя цель - дать верный ответ.";
            String taskContext = "";

            // Настройка длины ответа (чтобы не писала поэмы)
            int maxTokens = 20;

            switch (type) {
                // === СЛОВАРНЫЕ ЗАДАНИЯ ===
                case TASK_4:
                    taskContext = RulesKnowledgeBase.ORTHOEPY_DICT +
                            "\n\nЗадание: Выпиши слово с ошибкой. Ответ - одно слово.\n";
                    break;
                case TASK_5:
                    taskContext = RulesKnowledgeBase.PARONYMS_DICT +
                            "\n\nЗадание: Замени неверный пароним. Ответ - одно верное слово.\n";
                    break;
                case TASK_24:
                    taskContext = RulesKnowledgeBase.PHRASEOLOGY_DICT +
                            "\n\nЗадание: Выпиши фразеологизм в той форме, в которой он в тексте.\n";
                    maxTokens = 50;
                    break;

                // === ЦИФРОВЫЕ ЗАДАНИЯ (Пунктуация, Орфография) ===
                case TASK_16_21:
                case TASK_9_12:
                case TASK_13:
                case TASK_14:
                case TASK_15:
                    // 🔥 ЖЕСТКИЙ ПРОМПТ ДЛЯ ЦИФР
                    instruction = "Ты решаешь тест ЕГЭ. Из предложенных цифр выбери ТОЛЬКО те, которые являются правильным ответом.";
                    taskContext = "Задание: Напиши только цифры-ответы (слитно, без пробелов и запятых). Не переписывай все цифры из текста! Пример ответа: 124\n";
                    maxTokens = 10; // Ответ не может быть длиннее 10 символов
                    break;

                default:
                    taskContext = "Реши задание. Напиши ТОЛЬКО ответ.\n";
                    break;
            }

            String finalPrompt = instruction + "\n" + taskContext + "\nТекст задания:\n" + questionText + "\n\nОтвет:";

            JsonObject payload = new JsonObject();
            payload.addProperty("model", MODEL);
            payload.addProperty("prompt", finalPrompt);
            payload.addProperty("stream", false);

            JsonObject options = new JsonObject();
            options.addProperty("temperature", 0.1);
            options.addProperty("num_predict", maxTokens);
            options.addProperty("repeat_penalty", 1.2);
            payload.add("options", options);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(OLLAMA_URL))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(gson.toJson(payload), StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() == 200) {
                JsonObject jsonResponse = gson.fromJson(response.body(), JsonObject.class);
                String content = jsonResponse.get("response").getAsString();
                return formatToEGE(content);
            } else {
                return "ERROR";
            }

        } catch (Exception e) {
            return "OLLAMA_DOWN";
        }
    }

    private static String formatToEGE(String rawAnswer) {
        if (rawAnswer == null || rawAnswer.isEmpty()) return "ERROR";
        String clean = rawAnswer.replace("*", "").trim();

        // Если ответ цифровой
        if (clean.matches(".*\\d.*")) {
            String digits = clean.replaceAll("[^0-9]", "");
            // Если цифр слишком много (больше 6 для пунктуации) - это явно бред, обрезаем или помечаем
            if (digits.length() > 8) return "ERROR_LONG";
            return digits;
        }

        return clean.replaceAll("[^а-яА-ЯёЁ]", "").toUpperCase();
    }
}