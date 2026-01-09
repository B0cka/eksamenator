package com.B0cka;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;

public class SdamGiaParser {

    private static final String COOKIES = "__ddg1_=nOu7DRRQikiJbbF3Hp8d; tmr_lvid=afa900ea05c75d919d13e2b94b791c1e; tmr_lvidTS=1766322110802; _ym_uid=1766322111114094686; _ym_d=1766322111;";

    private static final String USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";

    public static void main(String[] args) {
        try {

            String testUrl = "https://rus-ege.sdamgia.ru/test?id=52708852&nt=True&pub=False&print=true";

            // 1) https://rus-ege.sdamgia.ru/test?id=52708724&nt=True&pub=False&print=true
            // 2) https://rus-ege.sdamgia.ru/test?id=52703190&nt=True&pub=False&print=true
            // 3) https://rus-ege.sdamgia.ru/test?id=52708852&nt=True&pub=False&print=true
            // 4) https://rus-ege.sdamgia.ru/test?id=52708883&nt=True&pub=False&print=true
            // 5) https://rus-ege.sdamgia.ru/test?id=52708930&nt=True&pub=False&print=true
            // 6) https://rus-ege.sdamgia.ru/test?id=52708939&nt=True&pub=False&print=true
            // 7) https://rus-ege.sdamgia.ru/test?id=52708952&nt=True&pub=False&print=true
            // 8) https://rus-ege.sdamgia.ru/test?id=52709427&nt=True&pub=False&print=true ОТВЕТЫ под другом обраб
            // 9) https://rus-ege.sdamgia.ru/test?id=52709352&nt=True&pub=False&print=true
            // 10) https://rus-ege.sdamgia.ru/test?id=52709370&nt=True&pub=False&print=true
            // 11) https://rus-ege.sdamgia.ru/test?id=52709385&nt=True&pub=False&print=true
            // 12) https://rus-ege.sdamgia.ru/test?id=52709466&nt=True&pub=False&print=true
            // 13) https://rus-ege.sdamgia.ru/test?id=52709479&nt=True&pub=False&print=true
            // 14) https://rus-ege.sdamgia.ru/test?id=52709496&nt=True&pub=False&print=true
            // 15) https://rus-ege.sdamgia.ru/test?id=52709508&nt=True&pub=False&print=true
            // 16) https://rus-ege.sdamgia.ru/test?id=52709517&nt=True&pub=False&print=true
            // 17) https://rus-ege.sdamgia.ru/test?id=52709533&nt=True&pub=False&print=true
            // 18) https://rus-ege.sdamgia.ru/test?id=52709543&nt=True&pub=False&print=true
            // 19) https://rus-ege.sdamgia.ru/test?id=52709562&nt=True&pub=False&print=true
            // 20) https://rus-ege.sdamgia.ru/test?id=52709576&nt=True&pub=False&print=true
            // 21) https://rus-ege.sdamgia.ru/test?id=52709592&nt=True&pub=False&print=true
            // 22) https://rus-ege.sdamgia.ru/test?id=52709603&nt=True&pub=False&print=true
            // 23) https://rus-ege.sdamgia.ru/test?id=52709620&nt=True&pub=False&print=true
            // 24) https://rus-ege.sdamgia.ru/test?id=52709638&nt=True&pub=False&print=true
            // 25) https://rus-ege.sdamgia.ru/test?id=52709649&nt=True&pub=False&print=true
            // 26) https://rus-ege.sdamgia.ru/test?id=52709666&nt=True&pub=False&print=true

            System.out.println("🚀 ПОДКЛЮЧАЮСЬ К HTML...");

            Document doc = Jsoup.connect(testUrl)
                    .userAgent(USER_AGENT)
                    .header("Cookie", COOKIES)
                    .maxBodySize(0)      // Качаем полностью, даже если очень много текста
                    .timeout(60000)      // Ждем долго
                    .get();

            Elements blocks = doc.select(".prob_maindiv");
            System.out.println("Найдено заданий: " + blocks.size());

            if (blocks.isEmpty()) {
                System.out.println("ПУСТО! Скорее всего, протухли COOKIES или сработала защита.");
                return;
            }

            for (Element block : blocks) {
                // --- 1. ID задания ---
                String realId = "???";
                Element numEl = block.selectFirst(".prob_nums a");
                if (numEl != null) realId = numEl.text();

                // --- 2. Текст перед заданием (если есть) ---
                String bigText = null;
                Element bigTextEl = block.selectFirst(".probtext");
                if (bigTextEl != null) {
                    bigText = cleanText(bigTextEl.text());
                }

                // --- 3. Текст самого задания ---
                String blockId = block.id();
                String num = blockId.replace("maindiv", "");
                Element bodyEl = doc.selectFirst("#body" + num);

                String qText = "";

                if (bodyEl != null) {
                    Element clone = bodyEl.clone();

                    // Чистка мусора в вопросе
                    clone.select(".solution, .probtext, .prob_nums, .minor, .prob_answer").remove();

                    // === Обработка 8 задания (Таблица) ===
                    Element flexTable = clone.selectFirst(".wrap_flex_table");
                    if (flexTable != null) {
                        StringBuilder task8Builder = new StringBuilder();
                        Elements columns = flexTable.select(".wrap_flex_table_col");
                        flexTable.remove();

                        clone.select("p").prepend("\\n");
                        String instruction = cleanText(clone.text());
                        if (!instruction.isEmpty()) task8Builder.append(instruction).append("\n\n");

                        for (Element col : columns) {
                            String colName = cleanText(col.select(".col_name").text());
                            task8Builder.append("🔹 ").append(colName).append(":\n");
                            Element colContent = col.selectFirst(".col_content");
                            if (colContent != null) {
                                colContent.select("p").prepend("\n");
                                colContent.select("br").append("\n");
                                task8Builder.append(cleanText(colContent.text())).append("\n\n");
                            }
                        }
                        qText = task8Builder.toString();
                    }
                    // === Обычные задания ===
                    else {
                        clone.select("p").prepend("\\n");
                        clone.select("br").append("\\n");
                        clone.select(".left_margin").prepend("\\n");
                        qText = clone.text();
                    }

                    qText = cleanText(qText).replace("\\n", "\n").replace("\n ", "\n").trim();
                }

                // --- 4. Ответ и Пояснение ---
                String answer = "❌ Скрыт";
                String explanation = "Нет пояснения";

                // Ищем ответ в .answer
                Element answerEl = block.selectFirst(".answer");
                if (answerEl != null) {
                    answer = cleanText(answerEl.text().replace("Ответ:", ""));
                }

                // Обрабатываем .solution
                Element solEl = block.selectFirst(".solution");
                if (solEl != null) {
                    // Если ответ не найден ранее, берем его из конца решения
                    if (answerEl == null && solEl.text().contains("Ответ:")) {
                        String txt = solEl.text();
                        answer = txt.substring(txt.lastIndexOf("Ответ:")).replace("Ответ:", "").trim();
                    }

                    // Формируем текст пояснения
                    Element solClone = solEl.clone();
                    solClone.select("p").prepend("\\n");
                    solClone.select("br").append("\\n");

                    String rawSol = solClone.text();

                    // Убираем "Ответ: ..." из пояснения
                    if (rawSol.contains("Ответ:")) {
                        rawSol = rawSol.substring(0, rawSol.lastIndexOf("Ответ:"));
                    }

                    // 🔥 ЧИСТИМ ОТ ЛИШНЕЙ ТЕОРИИ (Правила, примеры)
                    explanation = cutJunkTheory(rawSol);
                }

                // --- Вывод ---
                if (!qText.isEmpty() && qText.length() > 5) {
                    System.out.println("\n--------------------------------------------------");
                    System.out.println("🆔 ID: " + realId);

                    if (bigText != null) {
                        System.out.println("📜 [ТЕКСТ]: " + truncate(bigText, 80));
                    }

                    System.out.println("[ЗАДАНИЕ]:\n" + qText);
                    System.out.println("\n💡 [ПОЯСНЕНИЕ]:\n" + explanation);
                    System.out.println("\n✅ [ОТВЕТ]: " + answer);
                }
            }

            System.out.println("\n🎉 ГОТОВО! Заданий обработано: " + blocks.size());

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /**
     * Метод обрезает "мусорную" теорию, которая идет после решения.
     */
    private static String cutJunkTheory(String text) {
        if (text == null) return "Нет пояснения";

        String clean = cleanText(text).replace("\\n", "\n").replace("\n ", "\n");

        String[] stopPhrases = {
                "Пример 1:",
                "Пример 2:",
                "Правило 1",
                "Правило 2",
                "Примечание для учителей",
                "Пункт правила",
                "8.1.", "8.2.", "8.3.", "8.4.", "8.5.", "8.6.",
                "ВВЕДЕНИЕ.",
                "Приводимые ниже типы ошибок"
        };

        int cutIndex = clean.length();
        boolean found = false;

        for (String phrase : stopPhrases) {
            int index = clean.indexOf(phrase);
            if (index != -1 && index < cutIndex) {
                cutIndex = index;
                found = true;
            }
        }

        if (found) {
            clean = clean.substring(0, cutIndex);
        }

        return clean.trim();
    }

    private static String cleanText(String text) {
        if (text == null) return null;
        return text
                .replace("\u00AD", "")
                .replace("\u00A0", " ")
                .replace("\u200B", "")
                .trim();
    }

    private static String truncate(String text, int length) {
        if (text == null) return "";
        String clean = text.replace("\n", " ");
        if (clean.length() <= length) return clean;
        return clean.substring(0, length) + "...";
    }
}