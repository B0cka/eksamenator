//package com.B0cka.garb;
//
//import com.google.gson.*;
//import java.net.URI;
//import java.net.http.*;
//import java.nio.charset.StandardCharsets;
//import java.time.Duration;
//import java.util.List;
//
//public class GroqSolver {
//
//    private static final String API_URL = "https://api.groq.com/openai/v1/chat/completions";
//    private static final String API_KEY = System.getenv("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"); // без явного ключа
//
//    private static final List<String> MODELS = List.of(
//            "llama-3.1-70b-versatile",
//            "openai/gpt-oss-120b",
//            "llama-3.1-8b-instant"
//    );
//
//    private static final HttpClient client = HttpClient.newBuilder()
//            .connectTimeout(Duration.ofSeconds(30))
//            .build();
//
//    private static final Gson gson = new Gson();
//
//    public static String solve(FipiParserFinalBoss.TaskType type, String text) {
//        String userPrompt = buildPrompt(type, text);
//
//        for (String model : MODELS) {
//            try {
//                String answer = callGroq(model, userPrompt);
//                if (answer != null && !answer.isBlank())
//                    return format(answer);
//            } catch (Exception ignored) {}
//        }
//        return "ERROR";
//    }
//
//    private static String callGroq(String model, String user) throws Exception {
//        JsonObject body = new JsonObject();
//        JsonArray messages = new JsonArray();
//        messages.add(msg("user", user));
//        body.add("messages", messages);
//
//        // 2. Добавляем ВСЕ параметры из вашего JSON запроса
//        body.addProperty("model", model);
//        body.addProperty("temperature", 1);
//        body.addProperty("max_completion_tokens", 8192); // Внимание: некоторые API требуют max_tokens
//        body.addProperty("top_p", 1);
//        body.addProperty("stream", false);
//        body.addProperty("reasoning_effort", "medium"); // Параметр для o1-like моделей
//        body.add("stop", JsonNull.INSTANCE);
//
//        HttpRequest req = HttpRequest.newBuilder()
//                .uri(URI.create(API_URL))
//                .header("Content-Type", "application/json")
//                .header("Authorization", "Bearer " + API_KEY)
//                .POST(HttpRequest.BodyPublishers.ofString(gson.toJson(body), StandardCharsets.UTF_8))
//                .build();
//
//        HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString());
//        if (resp.statusCode() != 200) throw new RuntimeException(resp.body());
//
//        JsonObject json = JsonParser.parseString(resp.body()).getAsJsonObject();
//        return json.getAsJsonArray("choices")
//                .get(0).getAsJsonObject()
//                .getAsJsonObject("message")
//                .get("content").getAsString();
//    }
//
//    private static JsonObject msg(String role, String content) {
//        JsonObject o = new JsonObject();
//        o.addProperty("role", role);
//        o.addProperty("content", content);
//        return o;
//    }
//
//    private static String buildPrompt(FipiParserFinalBoss.TaskType type, String text) {
//        return switch (type) {
//            case TASK_4 -> RulesKnowledgeBase.ORTHOEPY_DICT + "\nВыпиши слово с ошибкой.\n" + text;
//            case TASK_5 -> RulesKnowledgeBase.PARONYMS_DICT + "\nЗамени неверный пароним.\n" + text;
//            case TASK_24 -> RulesKnowledgeBase.PHRASEOLOGY_DICT + "\nВыпиши фразеологизм.\n" + text;
//            case TASK_16_21, TASK_9_12, TASK_13, TASK_14, TASK_15 -> "Напиши ТОЛЬКО цифры-ответы.\n" + text;
//            default -> "Ответь кратко.\n" + text;
//        };
//    }
//
//    private static String format(String raw) {
//        raw = raw.replace("*", "").trim();
//        if (raw.matches(".*\\d.*"))
//            return raw.replaceAll("\\D", "");
//        return raw.replaceAll("[^а-яА-ЯёЁ]", "").toUpperCase();
//    }
//}
