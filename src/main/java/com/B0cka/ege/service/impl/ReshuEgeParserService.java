package com.B0cka.ege.service.impl;

import com.B0cka.ege.component.TaskIdCache;
import com.B0cka.ege.entity.TaskEntity;
import com.B0cka.ege.repository.TaskRepository;
import com.B0cka.ege.service.AdminServiceLink;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Slf4j
public class ReshuEgeParserService implements AdminServiceLink {

    @Value("${application.COOK.name}")
    private String COOKIES;

    private final TaskRepository taskRepository;
    private final TaskIdCache taskIdCache;

    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";

    // Регулярка для типа (нужна для нашей системы)
    private static final Pattern TYPE_PATTERN = Pattern.compile("Тип\\s+(\\d+)");

    @Async
    @Override
    public void parseAndSaveAsync(List<String> urls) {
        log.info("Начинаю парсинг {} ссылок (Old Logic)...", urls.size());

        for (int i = 0; i < urls.size(); i++) {
            String url = urls.get(i);
            log.info("Ссылка [{}/{}]: {}", i + 1, urls.size(), url);
            try {
                parseOnePage(url);
                Thread.sleep(1500); // Анти-бан
            } catch (Exception e) {
                log.error("Ошибка ссылки {}: {}", url, e.getMessage());
            }
        }

        log.info("Обновляю кэш...");
        taskIdCache.reg();
        log.info("Готово!");
    }

    private void parseOnePage(String url) throws Exception {
        Document doc = Jsoup.connect(url)
                .userAgent(USER_AGENT)
                .header("Cookie", COOKIES)
                .timeout(30000)
                .get();

        Elements blocks = doc.select(".prob_maindiv");
        if (blocks.isEmpty()) {
            log.warn("Пусто! Проверь куки.");
            return;
        }

        for (Element block : blocks) {
            try {
                // Вызываем ТВОЮ старую логику разбора
                TaskData t = parseBlockOldLogic(block, doc);

                if (t == null || t.text == null || t.text.length() < 5) continue;

                if (taskRepository.existsByExternalId(t.externalId)) continue;

                TaskEntity entity = TaskEntity.builder()
                        .source("RESHU")
                        .subject("rus")
                        .externalId(t.externalId)
                        .questionHtml(t.text)       // Твой форматированный текст
                        .answer(t.answer)
                        .solutionHtml(t.explanation) // Твое очищенное пояснение
                        .taskType(t.taskType)       // Тип (добавлен через Regex)
                        .build();

                taskRepository.save(entity);
                log.info("Saved: ID={} Type={}", t.externalId, t.taskType);

            } catch (Exception ex) {
                log.error("Ошибка парсинга блока: {}", ex.getMessage());
            }
        }
    }

    // === ТВОЯ СТАРАЯ ЛОГИКА (Адаптированная) ===
    private TaskData parseBlockOldLogic(Element block, Document doc) {
        // 1. ID и ТИП
        String realId = "???";
        String taskType = "UNKNOWN";

        Element numEl = block.selectFirst(".prob_nums");
        if (numEl != null) {
            String rawText = numEl.text();

            // Тип (Регулярка, которой не было в старом коде, но она нужна нам)
            Matcher matcher = TYPE_PATTERN.matcher(rawText);
            if (matcher.find()) taskType = matcher.group(1);

            // ID
            Element link = numEl.selectFirst("a");
            if (link != null) realId = cleanText(link.text());
        }

        // 2. ТЕКСТ ЗАДАНИЯ (Твой алгоритм с таблицами)
        String blockId = block.id();
        String num = blockId.replace("maindiv", "");
        Element bodyEl = doc.selectFirst("#body" + num);

        String qText = "";
        if (bodyEl != null) {
            Element clone = bodyEl.clone();
            clone.select(".solution, .probtext, .prob_nums, .minor, .prob_answer").remove();

            Element flexTable = clone.selectFirst(".wrap_flex_table");
            if (flexTable != null) {
                StringBuilder sb = new StringBuilder();
                Elements columns = flexTable.select(".wrap_flex_table_col");
                flexTable.remove();

                clone.select("p").prepend("\\n");
                String instruction = cleanText(clone.text());
                if (!instruction.isEmpty()) sb.append(instruction).append("\n\n");

                for (Element col : columns) {
                    String colName = cleanText(col.select(".col_name").text());
                    sb.append(colName).append(":\n");
                    Element colContent = col.selectFirst(".col_content");
                    if (colContent != null) {
                        colContent.select("p").prepend("\\n");
                        colContent.select("br").append("\\n");
                        sb.append(cleanText(colContent.text())).append("\n\n");
                    }
                }
                qText = sb.toString();
            } else {
                clone.select("p").prepend("\\n");
                clone.select("br").append("\\n");
                clone.select(".left_margin").prepend("\\n");
                qText = clone.text();
            }
            qText = cleanText(qText).replace("\\n", "\n").replace("\n ", "\n").trim();
        }

        // 3. ОТВЕТ и ПОЯСНЕНИЕ (Твой алгоритм)
        String answer = "СКРЫТ";
        String explanation = null;

        Element answerEl = block.selectFirst(".answer");
        if (answerEl != null) {
            answer = cleanText(answerEl.text().replace("Ответ:", ""));
        }

        Element solEl = block.selectFirst(".solution");
        if (solEl != null) {
            if (answerEl == null && solEl.text().contains("Ответ:")) {
                String txt = solEl.text();
                answer = txt.substring(txt.lastIndexOf("Ответ:")).replace("Ответ:", "").trim();
            }

            Element solClone = solEl.clone();
            solClone.select("p").prepend("\\n");
            solClone.select("br").append("\\n");

            String rawSol = solClone.text();
            if (rawSol.contains("Ответ:")) {
                rawSol = rawSol.substring(0, rawSol.lastIndexOf("Ответ:"));
            }

            explanation = cutJunkTheory(rawSol);
        }

        // Небольшая чистка ответа от лишних символов
        if (answer.endsWith(".")) answer = answer.substring(0, answer.length() - 1);
        if (answer.contains("|")) answer = answer.split("\\|")[0];

        return new TaskData(realId, qText, answer, explanation, taskType);
    }

    // === ТВОИ ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ ===

    private String cleanText(String text) {
        if (text == null) return null;
        return text
                .replace("\u00AD", "")
                .replace("\u00A0", " ")
                .replace("\u200B", "")
                .trim();
    }

    private String cutJunkTheory(String text) {
        if (text == null) return null;
        String clean = cleanText(text).replace("\\n", "\n").replace("\n ", "\n");

        String[] stopPhrases = {
                "Пример 1:", "Пример 2:", "Правило 1", "Правило 2",
                "Примечание для учителей", "Пункт правила",
                "8.1.", "8.2.", "8.3.", "8.4.", "8.5.", "8.6.",
                "ВВЕДЕНИЕ.", "Приводимые ниже типы ошибок"
        };

        int cutIndex = clean.length();
        boolean found = false;
        for (String phrase : stopPhrases) {
            int idx = clean.indexOf(phrase);
            if (idx != -1 && idx < cutIndex) {
                cutIndex = idx;
                found = true;
            }
        }
        if (found) clean = clean.substring(0, cutIndex);
        return clean.trim();
    }

    private record TaskData(String externalId, String text, String answer, String explanation, String taskType) {}
}