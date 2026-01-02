package com.B0cka;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;

public class SdamGiaHacker {
    public static void main(String[] args) {
        try {
            // 1. URL из твоего curl
            String url = "https://rus-ege.sdamgia.ru/test?id=52627964&nt=True&pub=False";

            // 2. Строка с печеньками (Cookies) из твоего curl.
            // Важно: они со временем протухнут, для теста сойдет, для продакшена надо получать свежие.
            String cookies = "__ddg1_=nOu7DRRQikiJbbF3Hp8d; tmr_lvid=afa900ea05c75d919d13e2b94b791c1e";

            Document doc = Jsoup.connect(url)
                    // ПРИТВОРЯЕМСЯ БРАУЗЕРОМ (User-Agent из curl)
                    .userAgent("Mozilla/5.0 (Linux; Android 6.0; Nexus 5 Build/MRA58N) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Mobile Safari/537.36")
                    // ОБМАНЫВАЕМ ЗАЩИТУ (говорим, что пришли с главной страницы)
                    .referrer("https://rus-ege.sdamgia.ru/")
                    // ВСТАВЛЯЕМ ПРОПУСК (Cookie)
                    .header("Cookie", cookies)
                    .timeout(10000)
                    .get();

            // 3. Проверка: выводим заголовок страницы, чтобы убедиться, что нас пустили
            System.out.println("Заголовок страницы: " + doc.title());

            System.out.println("--------------------------------------------------");

            // 1. Сначала ищем все основные блоки.
            // На РешуЕГЭ они лежат в .prob_maindiv
            Elements mainBlocks = doc.select(".prob_maindiv");

            System.out.println("Найдено блоков верхнего уровня: " + mainBlocks.size());

            for (Element block : mainBlocks) {

                // --- ШАГ А: Ищем, есть ли внутри "Большой текст" ---
                Element bigTextElement = block.selectFirst(".probtext");

                if (bigTextElement != null) {
                    System.out.println("\n📜 === НАЙДЕН ИСХОДНЫЙ ТЕКСТ ===");
                    // Jsoup берет текст даже из скрытых (display:none) блоков, так что "свернуть" нам не помеха
                    String fullText = bigTextElement.text();
                    System.out.println(fullText + "...");
                    System.out.println("================================\n");

                    // ТУТ НАДО БУДЕТ СОХРАНИТЬ ТЕКСТ В БД И ЗАПОМНИТЬ ЕГО ID
                }

                // --- ШАГ Б: Ищем задания внутри этого же блока ---
                Elements questions = block.select(".pbody"); // Ищем тексты заданий

                for (Element q : questions) {
                    // Пропускаем сам большой текст, если он вдруг попал в выборку
                    if (q.parents().hasClass("probtext")) continue;

                    String qId = q.id().replace("body", ""); // Чистим ID
                    String qText = q.text();

                    if (!qId.isEmpty() && !qId.startsWith("text")) { // Игнорим ID текста
                        System.out.println("   ❓ Задание [" + qId + "]: " +
                                qText + "...");
                    }
                }
            }

        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}