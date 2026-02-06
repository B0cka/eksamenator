//package com.B0cka.garb;
//
//import com.google.gson.Gson;
//import com.google.gson.JsonArray;
//import com.google.gson.JsonObject;
//
//import java.net.URI;
//import java.net.http.HttpClient;
//import java.net.http.HttpRequest;
//import java.net.http.HttpResponse;
//import java.nio.charset.StandardCharsets;
//
//public class OpenRouterSolver {
//
//    // Вставь сюда СВОЙ НОВЫЙ ключ
//    private static final String API_KEY = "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";
//    private static final String MODEL = "google/gemma-3-27b-it:free";
//    private static final Gson gson = new Gson();
//    private static final HttpClient client = HttpClient.newHttpClient();
//
//    public static String solve(FipiParserFinalBoss.TaskType type, String questionText) {
//        try {
//            String systemPrompt = "Ты учитель русского языка. Твоя задача — решить задание ЕГЭ.";
//            String userPrompt = questionText;
//
//            switch (type) {
//                case TASK_4:
//                    userPrompt = RulesKnowledgeBase.ORTHOEPY_DICT +
//                            "\n\nЗадание: Выпиши слово с НЕВЕРНЫМ ударением (или по условию). Ищи слово строго в списке выше. " +
//                            "Ответ должен быть одним словом, как в списке (с правильным ударением или исправленным).\n" + questionText;
//                    break;
//
//                case TASK_5:
//                    userPrompt = RulesKnowledgeBase.PARONYMS_DICT +
//                            "\n\nЗадание: Найди в предложении слово, употребленное неверно (пароним). " +
//                            "Подбери к нему пару из списка выше и запиши ЭТО ПРАВИЛЬНОЕ слово. " +
//                            "Ответ - одно слово в нужной форме.\n" + questionText;
//                    break;
//
//                case TASK_24: // Фразеологизмы
//                    userPrompt = RulesKnowledgeBase.PHRASEOLOGY_DICT +
//                            "\n\nЗадание: Найди в тексте или предложениях фразеологизм, который есть в списке выше. " +
//                            "Выпиши этот фразеологизм в той форме, в которой он стоит в тексте (или начальной, как просит задание).\n" + questionText;
//                    break;
//
//                default:
//                    userPrompt = questionText + "\n\nРеши задание ЕГЭ. Напиши ТОЛЬКО сам ответ. Если это слова - пиши их слитно.";
//                    break;
//            }
//
//            JsonObject payload = new JsonObject();
//            payload.addProperty("model", MODEL);
//            payload.addProperty("temperature", 0.1); // Минимальная креативность для точности
//            payload.addProperty("max_tokens", 64);
//
//            JsonArray messages = new JsonArray();
//
//            JsonObject sysMsg = new JsonObject();
//            sysMsg.addProperty("role", "system");
//            sysMsg.addProperty("content", systemPrompt);
//            messages.add(sysMsg);
//
//            JsonObject userMsg = new JsonObject();
//            userMsg.addProperty("role", "user");
//            userMsg.addProperty("content", userPrompt);
//            messages.add(userMsg);
//
//            payload.add("messages", messages);
//
//            HttpRequest request = HttpRequest.newBuilder()
//                    .uri(URI.create("https://openrouter.ai/api/v1/chat/completions"))
//                    .header("Authorization", "Bearer " + API_KEY)
//                    .header("Content-Type", "application/json")
//                    .POST(HttpRequest.BodyPublishers.ofString(gson.toJson(payload), StandardCharsets.UTF_8))
//                    .build();
//
//            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
//
//            if (response.statusCode() == 200) {
//                JsonObject jsonResponse = gson.fromJson(response.body(), JsonObject.class);
//                String content = jsonResponse.getAsJsonArray("choices")
//                        .get(0).getAsJsonObject()
//                        .getAsJsonObject("message")
//                        .get("content").getAsString();
//
//                String cleanContent = content.trim().replaceAll("^\"|\"$|\\.$", "");
//                return formatToEGE(cleanContent);
//            } else {
//                System.err.println("API Error: " + response.statusCode() + " " + response.body());
//                return "ERROR";
//            }
//
//        } catch (Exception e) {
//            e.printStackTrace();
//            return "EXCEPTION";
//        }
//    }
//    private static String formatToEGE(String rawAnswer) {
//        if (rawAnswer == null || rawAnswer.equals("ERROR")) return "ERROR";
//
//        if (rawAnswer.matches(".*\\d.*")) {
//            return rawAnswer.replaceAll("[^0-9]", "");
//        }
//
//        return rawAnswer.replaceAll("[^а-яА-ЯёЁ]", "").toUpperCase();
//    }
//}
