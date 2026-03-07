//package com.B0cka.garb;
//
//import com.google.gson.Gson;
//import com.google.gson.JsonObject;
//
//import java.net.URI;
//import java.net.http.HttpClient;
//import java.net.http.HttpRequest;
//import java.net.http.HttpResponse;
//import java.nio.charset.StandardCharsets;
//import java.time.Duration;
//
//public class OllamaSolver {
//
//    // Твоя модель
//    private static final String MODEL = "yandex/YandexGPT-5-Lite-8B-instruct-GGUF:latest";
//    private static final String OLLAMA_URL = "http://localhost:11434/api/generate";
//
//    private static final Gson gson = new Gson();
//    private static final HttpClient client = HttpClient.newBuilder()
//            .connectTimeout(Duration.ofSeconds(45)) // Чуть увеличил тайм-аут
//            .build();
//
//    public static String solve(FipiParserFinalBoss.TaskType type, String questionText) {
//        try {
//            String instruction = "Ты эксперт ЕГЭ. Твоя цель - дать верный ответ.";
//            String taskContext = "";
//            int maxTokens = 20;
//
//            switch (type) {
//                case TASK_4:
//                    taskContext = RulesKnowledgeBase.ORTHOEPY_DICT +
//                            "\n\nЗадание: Выпиши слово с ошибкой. Ответ - одно слово.\n";
//                    break;
//                case TASK_5:
//                    taskContext = RulesKnowledgeBase.PARONYMS_DICT +
//                            "\n\nЗадание: Замени неверный пароним. Ответ - одно верное слово.\n";
//                    break;
//                case TASK_24:
//                    taskContext = RulesKnowledgeBase.PHRASEOLOGY_DICT +
//                            "\n\nЗадание: Выпиши фразеологизм в той форме, в которой он в тексте.\n";
//                    maxTokens = 50;
//                    break;
//
//                case TASK_16_21:
//                case TASK_9_12:
//                case TASK_13:
//                case TASK_14:
//                case TASK_15:
//                    instruction = "Ты решаешь тест ЕГЭ. Из предложенных цифр выбери ТОЛЬКО те, которые являются правильным ответом.";
//                    taskContext = "Задание: Напиши только цифры-ответы (слитно, без пробелов и запятых). Не переписывай все цифры из текста! Пример ответа: 124\n";
//                    maxTokens = 10;
//                    break;
//
//                default:
//                    taskContext = "Реши задание. Напиши ТОЛЬКО ответ.\n";
//                    break;
//            }
//
//            String finalPrompt = instruction + "\n" + taskContext +
//                    "\nТекст задания:\n" + questionText + "\n\nОтвет:";
//
//            JsonObject payload = new JsonObject();
//            payload.addProperty("model", MODEL);
//            payload.addProperty("prompt", finalPrompt);
//            payload.addProperty("stream", false);
//
//            JsonObject options = new JsonObject();
//            options.addProperty("temperature", 0.1);
//            options.addProperty("num_predict", maxTokens);
//            options.addProperty("repeat_penalty", 1.2);
//            payload.add("options", options);
//
//            HttpRequest request = HttpRequest.newBuilder()
//                    .uri(URI.create(OLLAMA_URL))
//                    .header("Content-Type", "application/json")
//                    .POST(HttpRequest.BodyPublishers.ofString(gson.toJson(payload), StandardCharsets.UTF_8))
//                    .build();
//
//            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
//
//            if (response.statusCode() == 200) {
//                JsonObject jsonResponse = gson.fromJson(response.body(), JsonObject.class);
//                String content = jsonResponse.get("response").getAsString();
//                return formatToEGE(type, content);
//            } else {
//                return "ERROR";
//            }
//
//        } catch (Exception e) {
//            return "OLLAMA_DOWN";
//        }
//    }
//
//    private static String formatToEGE(FipiParserFinalBoss.TaskType type, String rawAnswer) {
//        if (rawAnswer == null || rawAnswer.isEmpty()) return "ERROR";
//
//        String clean = rawAnswer.replace("*", "").trim();
//
//        // 1. Если есть цифры – это цифровое задание
//        if (clean.matches(".*\\d.*")) {
//            String digits = clean.replaceAll("[^0-9]", "");
//            if (digits.isEmpty()) return "ERROR";
//
//            // Ограничение длины, как было
//            if (digits.length() > 8) return "ERROR_LONG";
//
//            // Сортируем и убираем дубликаты – для задач "укажите номера ответов"
//            char[] arr = digits.toCharArray();
//            java.util.Arrays.sort(arr);
//            StringBuilder sb = new StringBuilder();
//            char prev = 0;
//            for (char c : arr) {
//                if (c != prev) {
//                    sb.append(c);
//                    prev = c;
//                }
//            }
//            return sb.toString(); // например, "3211" -> "123"
//        }
//
//        // 2. Словесные ответы
//
//        // Для фразеологизмов (TASK_24) нужно сохранить несколько слов
//        if (type == FipiParserFinalBoss.TaskType.TASK_24) {
//            // Оставляем только русские буквы, пробелы и дефисы
//            String s = clean.replaceAll("[^А-Яа-яЁё\\s-]", " ");
//            s = s.replaceAll("\\s+", " ").trim();
//            return s.toUpperCase(); // ФИПИ к регистру не придирается
//        }
//
//        // Для остальных словесных задач (4,5, местоимения/союзы и т.д.)
//        // берем ТОЛЬКО первое слово по-русски
//        java.util.regex.Matcher m =
//                java.util.regex.Pattern.compile("[А-Яа-яЁё-]+").matcher(clean);
//        if (m.find()) {
//            return m.group().toUpperCase();
//        }
//
//        // Ничего подходящего не нашли
//        return "ERROR";
//    }
//}