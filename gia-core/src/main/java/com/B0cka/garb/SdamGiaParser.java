//
//package com.B0cka.garb;
//
//import org.jsoup.Jsoup;
//import org.jsoup.nodes.Document;
//import org.jsoup.select.Elements;
//
//import java.util.ArrayList;
//import java.util.List;
//
//public class SdamGiaParser {
//
//    private static final String COOKIES = "__ddg1_=nOu7DRRQikiJbbF3Hp8d; tmr_lvid=afa900ea05c75d919d13e2b94b791c1e; tmr_lvidTS=1766322110802; _ym_uid=1766322111114094686; _ym_d=1766322111;";
//    private static final String USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";
//
//    // Создаем список для хранения ссылок
//    private static final List<String> URLS = new ArrayList<>();
//
//    // Заполняем список при запуске программы
//    static {
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52708724&nt=True&pub=False&print=true"); // 0
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52703190&nt=True&pub=False&print=true"); // 1
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52708852&nt=True&pub=False&print=true"); // 2
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52708883&nt=True&pub=False&print=true"); // 3
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52708930&nt=True&pub=False&print=true"); // 4
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52708939&nt=True&pub=False&print=true"); // 5
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52708952&nt=True&pub=False&print=true"); // 6
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52709427&nt=True&pub=False&print=true"); // 7 (Тот самый с ответами)
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52709352&nt=True&pub=False&print=true"); // 8
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52709370&nt=True&pub=False&print=true"); // 9
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52709385&nt=True&pub=False&print=true"); // 10
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52709466&nt=True&pub=False&print=true"); // 11
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52709479&nt=True&pub=False&print=true"); // 12
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52709496&nt=True&pub=False&print=true"); // 13
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52709508&nt=True&pub=False&print=true"); // 14
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52709517&nt=True&pub=False&print=true"); // 15
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52709533&nt=True&pub=False&print=true"); // 16
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52709543&nt=True&pub=False&print=true"); // 17
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52709562&nt=True&pub=False&print=true"); // 18
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52709576&nt=True&pub=False&print=true"); // 19
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52709592&nt=True&pub=False&print=true"); // 20 (100 заданий)
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52709603&nt=True&pub=False&print=true"); // 21 (72 задания)
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52709620&nt=True&pub=False&print=true"); // 22 (31 задание)
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52709638&nt=True&pub=False&print=true"); // 23 (62 задания)
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52709649&nt=True&pub=False&print=true"); // 24 (62 задания)
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52709666&nt=True&pub=False&print=true"); // 25 (62 задания)
//    }
//
//    public static void main(String[] args) {
//        // ПРИМЕР 1: Запустить только 21-й вариант (индекс 20)
////        int a = 25;
////        System.out.println("🏁 Запускаю вариант №" + a);
////        parseTest(URLS.get(a - 1));
//
//        // ПРИМЕР 2: Если захочешь пройтись по ВСЕМ вариантам сразу, раскомментируй это:
//
//        for (int i = 0; i < URLS.size(); i++) {
//            System.out.println("\n\n#############################################");
//            int c = i + 1;
//            System.out.println("ЗАПУСК ВАРИАНТА ИНДЕКС: " + c);
//            System.out.println("#############################################");
//            parseTest(URLS.get(i));
//        }
//
//    }
//
//    // Вся логика парсинга вынесена в отдельный метод
//    public static void parseTest(String url) {
//        try {
//            System.out.println("🚀 ПОДКЛЮЧАЮСЬ: " + url);
//
//            Document doc = Jsoup.connect(url)
//                    .userAgent(USER_AGENT)
//                    .header("Cookie", COOKIES)
//                    .maxBodySize(0)
//                    .timeout(60000)
//                    .get();
//
//            Elements blocks = doc.select(".prob_maindiv");
//            System.out.println("Найдено заданий: " + blocks.size());
////
////            if (blocks.isEmpty()) {
////                System.out.println("ПУСТО! Скорее всего, протухли COOKIES или сработала защита.");
////                return;
////            }
////
////            for (Element block : blocks) {
////                // --- 1. ID задания ---
////                String realId = "???";
////                Element numEl = block.selectFirst(".prob_nums a");
////                if (numEl != null) realId = numEl.text();
////
////                // --- 2. Текст перед заданием ---
////                String bigText = null;
////                Element bigTextEl = block.selectFirst(".probtext");
////                if (bigTextEl != null) {
////                    bigText = cleanText(bigTextEl.text());
////                }
////
////                // --- 3. Текст задания ---
////                String blockId = block.id();
////                String num = blockId.replace("maindiv", "");
////                Element bodyEl = doc.selectFirst("#body" + num);
////
////                String qText = "";
////
////                if (bodyEl != null) {
////                    Element clone = bodyEl.clone();
////                    clone.select(".solution, .probtext, .prob_nums, .minor, .prob_answer").remove();
////
////                    // === 8 ЗАДАНИЕ (Таблица) ===
////                    Element flexTable = clone.selectFirst(".wrap_flex_table");
////                    if (flexTable != null) {
////                        StringBuilder task8Builder = new StringBuilder();
////                        Elements columns = flexTable.select(".wrap_flex_table_col");
////                        flexTable.remove();
////
////                        clone.select("p").prepend("\\n");
////                        String instruction = cleanText(clone.text());
////                        if (!instruction.isEmpty()) task8Builder.append(instruction).append("\n\n");
////
////                        for (Element col : columns) {
////                            String colName = cleanText(col.select(".col_name").text());
////                            task8Builder.append("🔹 ").append(colName).append(":\n");
////                            Element colContent = col.selectFirst(".col_content");
////                            if (colContent != null) {
////                                colContent.select("p").prepend("\n");
////                                colContent.select("br").append("\n");
////                                task8Builder.append(cleanText(colContent.text())).append("\n\n");
////                            }
////                        }
////                        qText = task8Builder.toString();
////                    }
////                    // === ОБЫЧНЫЕ ЗАДАНИЯ ===
////                    else {
////                        clone.select("p").prepend("\\n");
////                        clone.select("br").append("\\n");
////                        clone.select(".left_margin").prepend("\\n");
////                        qText = clone.text();
////                    }
////                    qText = cleanText(qText).replace("\\n", "\n").replace("\n ", "\n").trim();
////                }
////
////                // --- 4. Ответ и Пояснение ---
////                String answer = "❌ Скрыт";
////                String explanation = "Нет пояснения";
////
////                Element answerEl = block.selectFirst(".answer");
////                if (answerEl != null) {
////                    answer = cleanText(answerEl.text().replace("Ответ:", ""));
////                }
////
////                Element solEl = block.selectFirst(".solution");
////                if (solEl != null) {
////                    if (answerEl == null && solEl.text().contains("Ответ:")) {
////                        String txt = solEl.text();
////                        answer = txt.substring(txt.lastIndexOf("Ответ:")).replace("Ответ:", "").trim();
////                    }
////
////                    Element solClone = solEl.clone();
////                    solClone.select("p").prepend("\\n");
////                    solClone.select("br").append("\\n");
////
////                    String rawSol = solClone.text();
////                    if (rawSol.contains("Ответ:")) {
////                        rawSol = rawSol.substring(0, rawSol.lastIndexOf("Ответ:"));
////                    }
////
////                    explanation = cutJunkTheory(rawSol);
////                }
////
////                // --- Вывод ---
////                if (!qText.isEmpty() && qText.length() > 5) {
////                    System.out.println("\n--------------------------------------------------");
////                    System.out.println("🆔 ID: " + realId);
////
////                    if (bigText != null) {
////                        System.out.println("📜 [ТЕКСТ]: " + truncate(bigText, 80));
////                    }
////
////                    System.out.println("[ЗАДАНИЕ]:\n" + qText);
////                    System.out.println("\n💡 [ПОЯСНЕНИЕ]:\n" + explanation);
////                    System.out.println("\n✅ [ОТВЕТ]: " + answer);
////                }
////            }
////            System.out.println("\n🎉 ВАРИАНТ ЗАВЕРШЕН!");
////
//        } catch (Exception e) {
//            e.printStackTrace();
//        }
//    }
////
////    private static String cutJunkTheory(String text) {
////        if (text == null) return "Нет пояснения";
////
////        String clean = cleanText(text).replace("\\n", "\n").replace("\n ", "\n");
////        String[] stopPhrases = {
////                "Пример 1:", "Пример 2:", "Правило 1", "Правило 2",
////                "Примечание для учителей", "Пункт правила",
////                "8.1.", "8.2.", "8.3.", "8.4.", "8.5.", "8.6.",
////                "ВВЕДЕНИЕ.", "Приводимые ниже типы ошибок"
////        };
////
////        int cutIndex = clean.length();
////        boolean found = false;
////        for (String phrase : stopPhrases) {
////            int index = clean.indexOf(phrase);
////            if (index != -1 && index < cutIndex) {
////                cutIndex = index;
////                found = true;
////            }
////        }
////        if (found) clean = clean.substring(0, cutIndex);
////        return clean.trim();
////    }
////
////    private static String cleanText(String text) {
////        if (text == null) return null;
////        return text.replace("\u00AD", "").replace("\u00A0", " ").replace("\u200B", "").trim();
////    }
////
////    private static String truncate(String text, int length) {
////        if (text == null) return "";
////        String clean = text.replace("\n", " ");
////        if (clean.length() <= length) return clean;
////        return clean.substring(0, length) + "...";
////    }
//}