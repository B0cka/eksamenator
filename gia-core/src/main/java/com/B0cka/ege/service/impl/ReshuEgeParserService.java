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

import java.time.Duration;
import java.util.List;
import java.util.Optional;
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

    private static final Pattern TYPE_PATTERN = Pattern.compile("Тип[\\s\\u00A0]+(\\d+)");

    @Async
    @Override
    public void parseAndSaveAsync(List<String> urls) {
        log.info("Начинаю парсинг {} ссылок...", urls.size());

        for (int i = 0; i < urls.size(); i++) {
            String url = urls.get(i);
            log.info("Ссылка [{}/{}]: {}", i + 1, urls.size(), url);

            try {
                parseOnePage(url);
                Thread.sleep(1500);
            } catch (Exception e) {
                log.error("Ошибка ссылки {}: {}", url, e.getMessage(), e);
            }
        }

        log.info("Обновляю кэш...");
        taskIdCache.reg();
        log.info("Готово!");
    }

    private void parseOnePage(String url) throws Exception {
        Document doc = Jsoup.connect(url)
                .userAgent(USER_AGENT)
                .header("Cookie", COOKIES == null ? "" : COOKIES)
                .maxBodySize(0)
                .timeout((int) Duration.ofSeconds(60).toMillis())
                .get();

        Elements blocks = doc.select(".prob_maindiv");
        log.info("Найдено заданий: {}", blocks.size());

        if (blocks.isEmpty()) {
            log.warn("Пусто! Возможно, куки/защита.");
            return;
        }

        for (Element block : blocks) {
            try {
                TaskData t = parseBlock(block, doc);
                if (t == null || t.externalId == null || t.externalId.isBlank()) continue;
                if (t.text == null || t.text.length() < 5) continue;

                // если хочешь только insert — оставь exists + continue.
                // если хочешь обновлять — используй findByExternalId.
                Optional<TaskEntity> existing = taskRepository.findByExternalId(t.externalId);

                TaskEntity entity = existing.orElseGet(() -> TaskEntity.builder()
                        .source("RESHU")
                        .subject("rus")
                        .externalId(t.externalId)
                        .build()
                );

                entity.setSource("RESHU");
                entity.setSubject("rus");
                entity.setExternalId(t.externalId);

                entity.setTaskType(t.taskType);
                entity.setQuestionHtml(t.text);
                entity.setAnswer(t.answer);
                entity.setSolutionHtml(t.explanation);

                taskRepository.save(entity);
                log.info("Saved/Updated extId={} type={}", t.externalId, t.taskType);

            } catch (Exception ex) {
                log.error("Ошибка парсинга блока: {}", ex.getMessage(), ex);
            }
        }
    }

    private TaskData parseBlock(Element block, Document doc) {
        // ===== 1) externalId =====
        String externalId = "???";
        Element idEl = block.selectFirst(".prob_nums a");
        if (idEl != null) externalId = cleanText(idEl.text());

        // ===== 2) taskType =====
        String taskType = null;
        Element numsEl = block.selectFirst(".prob_nums");
        if (numsEl != null) {
            String txt = numsEl.text();
            if (txt != null) {
                txt = txt.replace('\u00A0', ' ');
                Matcher m = TYPE_PATTERN.matcher(txt);
                if (m.find()) taskType = m.group(1);
            }
        }

        // ===== 3) instruction (формулировка) из #body<num> =====
        String instruction = "";
        String blockId = block.id(); // maindivNNN
        String num = blockId.replace("maindiv", "");
        Element bodyEl = doc.selectFirst("#body" + num);

        if (bodyEl != null) {
            instruction = extractInstructionFromBody(bodyEl);
        }

        // ===== 4) context (большой текст) =====
        // Самый надёжный путь: #text<externalId> (как на твоих скринах)
        String context = "";
        if (externalId != null && !externalId.isBlank() && !"???".equals(externalId)) {
            Element ctx = block.selectFirst("#text" + externalId + " .pbody");
            if (ctx == null) ctx = block.selectFirst("#text" + externalId);
            if (ctx == null) ctx = doc.selectFirst("#text" + externalId + " .pbody");
            if (ctx == null) ctx = doc.selectFirst("#text" + externalId);
            context = extractNiceText(ctx);
        }

        // fallback (если нет #text<id>)
        if (context.isBlank()) context = extractNiceText(block.selectFirst(".probtext[data-text_id] .pbody"));
        if (context.isBlank()) context = extractNiceText(block.selectFirst(".probtext[data-text_id]"));
        if (context.isBlank()) context = extractNiceText(block.selectFirst(".probtext .pbody"));
        if (context.isBlank()) context = extractNiceText(block.selectFirst(".probtext"));

        // ===== 5) итоговый текст: СНАЧАЛА instruction, ПОТОМ context =====
        String text = mergeNoDupTopBottom(instruction, context);

        // ===== 6) answer + explanation =====
        String answer = "СКРЫТ";
        String explanation = null;

        Element answerEl = block.selectFirst(".answer");
        if (answerEl != null) {
            answer = cleanText(answerEl.text().replace("Ответ:", ""));
        }

        Element solEl = block.selectFirst(".solution");
        if (solEl != null) {
            if ((answerEl == null) && solEl.text().contains("Ответ:")) {
                String txt = solEl.text();
                answer = txt.substring(txt.lastIndexOf("Ответ:"))
                        .replace("Ответ:", "")
                        .trim();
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

        if (answer != null) {
            if (answer.endsWith(".")) answer = answer.substring(0, answer.length() - 1);
            if (answer.contains("|")) answer = answer.split("\\|")[0];
            answer = answer.trim();
        }

        return new TaskData(externalId, text, answer, explanation, taskType);
    }

    private String extractInstructionFromBody(Element bodyEl) {
        Element clone = bodyEl.clone();
        // здесь не трогаем probtext — он обычно отдельно (#text<id>)
        clone.select(".solution, .prob_nums, .minor, .prob_answer, .answer").remove();

        Element flexTable = clone.selectFirst(".wrap_flex_table");
        if (flexTable != null) {
            StringBuilder sb = new StringBuilder();
            Elements columns = flexTable.select(".wrap_flex_table_col");
            flexTable.remove();

            clone.select("p").prepend("\\n");
            String head = cleanText(clone.text());
            if (!head.isEmpty()) sb.append(head).append("\n\n");

            for (Element col : columns) {
                String colName = cleanText(col.select(".col_name").text());
                if (!colName.isEmpty()) sb.append(colName).append(":\n");

                Element colContent = col.selectFirst(".col_content");
                if (colContent != null) {
                    colContent.select("p").prepend("\\n");
                    colContent.select("br").append("\\n");
                    sb.append(cleanText(colContent.text())).append("\n\n");
                }
            }
            return normalizeNewlines(sb.toString());
        }

        clone.select("p").prepend("\\n");
        clone.select("br").append("\\n");
        clone.select(".left_margin").prepend("\\n");

        return normalizeNewlines(clone.text());
    }

    private String extractNiceText(Element el) {
        if (el == null) return "";
        Element c = el.clone();
        c.select("p").prepend("\\n");
        c.select("br").append("\\n");
        c.select(".left_margin").prepend("\\n");
        return normalizeNewlines(c.text());
    }

    private String mergeNoDupTopBottom(String top, String bottom) {
        String a = normalizeNewlines(top);
        String b = normalizeNewlines(bottom);

        if (a.isBlank()) return b;
        if (b.isBlank()) return a;

        String aCmp = a.replaceAll("\\s+", " ").trim();
        String bCmp = b.replaceAll("\\s+", " ").trim();

        if (aCmp.contains(bCmp)) return a;
        if (bCmp.contains(aCmp)) return b;

        return (a + "\n\n" + b).trim();
    }

    private String normalizeNewlines(String s) {
        if (s == null) return "";
        String t = cleanText(s)
                .replace("\\n", "\n")
                .replace("\r", "")
                .replace("\n ", "\n")
                .trim();
        t = t.replaceAll("\n{3,}", "\n\n");
        return t;
    }

    private String cleanText(String text) {
        if (text == null) return "";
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