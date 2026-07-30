package com.B0cka.serviceInterfase.impl;

import com.B0cka.common.dto.FipiTaskDto;
import com.B0cka.serviceInterfase.ParserOgeReshService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Slf4j
public class ReshuOgeParserService implements ParserOgeReshService {

    @Value("${application.COOK.name}")
    private String COOKIES;

    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";

    private static final Pattern TYPE_PATTERN = Pattern.compile("Тип[\\s\\u00A0]+(\\d+)");
    private static final Pattern OGE_D_PATTERN = Pattern.compile("Д\\s*(\\d+)");

    @Override
    public List<FipiTaskDto> parseOgeTasks(List<String> urls, String subjectName) {
        log.info("Начинаю парсинг {} ссылок...", urls.size());

        List<FipiTaskDto> result = new ArrayList<>();

        for (int i = 0; i < urls.size(); i++) {
            String url = urls.get(i);
            log.info("Ссылка [{}/{}]: {}", i + 1, urls.size(), url);

            try {
                List<FipiTaskDto> pageTasks = parseOnePage(url, subjectName);
                result.addAll(pageTasks);
                Thread.sleep(1500);
            } catch (Exception e) {
                log.error("Ошибка ссылки {}: {}", url, e.getMessage(), e);
            }
        }

        log.info("Готово! Всего задач: {}", result.size());
        return result;
    }

    private List<FipiTaskDto> parseOnePage(String url, String subjectName) throws Exception {
        List<FipiTaskDto> tasks = new ArrayList<>();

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
            return tasks;
        }

        for (Element block : blocks) {
            try {
                TaskData t = parseBlock(block, doc);
                if (t == null || t.externalId == null || t.externalId.isBlank()) continue;
                if (t.mergedText == null || t.mergedText.length() < 3) continue;

                SplitResult split = splitOgeTask(
                        t.mergedText,
                        t.taskType,
                        t.bodyEl,
                        t.taskTextRaw
                );

                FipiTaskDto entity = FipiTaskDto.builder()
                        .source("RESHU")
                        .grade(9L)
                        .subject(subjectName)
                        .externalId(t.externalId)
                        .taskType(t.taskType)
                        .formulation(split.formulation())
                        .taskText(split.taskText())
                        .questions(split.questions())
                        .answer(t.answer)
                        .solutionHtml(t.explanation)
                        .build();

                tasks.add(entity);
                log.info("Parsed extId={} type={}", t.externalId, t.taskType);

            } catch (Exception ex) {
                log.error("Ошибка парсинга блока: {}", ex.getMessage(), ex);
            }
        }

        return tasks;
    }

    private TaskData parseBlock(Element block, Document doc) {
        String externalId = "???";
        Element idEl = block.selectFirst(".prob_nums a");
        if (idEl != null) {
            externalId = cleanText(idEl.text());
        }

        Element numsEl = block.selectFirst(".prob_nums");
        String taskType = extractTaskType(numsEl);

        if (taskType == null) {
            log.warn("Не удалось определить taskType для externalId={}, numsText={}",
                    externalId,
                    numsEl != null ? numsEl.text() : "null");
        }

        String instruction = "";
        String blockId = block.id();
        String num = blockId.replace("maindiv", "");
        Element bodyEl = doc.selectFirst("#body" + num);

        if (bodyEl != null) {
            instruction = extractInstructionFromBody(bodyEl);
        }

        String context = "";
        if (externalId != null && !externalId.isBlank() && !"???".equals(externalId)) {
            Element ctx = block.selectFirst("#text" + externalId + " .pbody");
            if (ctx == null) ctx = block.selectFirst("#text" + externalId);
            if (ctx == null) ctx = doc.selectFirst("#text" + externalId + " .pbody");
            if (ctx == null) ctx = doc.selectFirst("#text" + externalId);
            context = extractNiceText(ctx);
        }

        if (context.isBlank()) context = extractNiceText(block.selectFirst(".probtext[data-text_id] .pbody"));
        if (context.isBlank()) context = extractNiceText(block.selectFirst(".probtext[data-text_id]"));
        if (context.isBlank()) context = extractNiceText(block.selectFirst(".probtext .pbody"));
        if (context.isBlank()) context = extractNiceText(block.selectFirst(".probtext"));

        String mergedText = mergeNoDupTopBottom(instruction, context);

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

        return new TaskData(
                9L,
                externalId,
                mergedText,
                context,

                answer,
                explanation,
                taskType,
                bodyEl
        );
    }

    /**
     * Главная логика split для ОГЭ:
     * 1. flex-table -> formulation + questions
     * 2. типы 2/3/10/11/12 -> body: formulation+questions, probtext: taskText
     * 3. типы 5/6 -> первые 2 блока в formulation, остальные в questions
     * 4. типы 7/8/9 -> первый блок в formulation, остальные в questions
     * 5. иначе всё в formulation
     */
    private SplitResult splitOgeTask(String mergedText, String taskType, Element bodyEl, String extractedTaskText) {
        if (mergedText == null || mergedText.isBlank()) {
            return new SplitResult("", "", "");
        }

        SplitResult flexSplit = splitOgeBodyByFlexTable(bodyEl);
        if (flexSplit != null) {
            return flexSplit;
        }

        if (isBodyPromptWithExternalTextType(taskType)) {
            return splitBodyPromptAndQuestions(bodyEl, extractedTaskText);
        }

        if (isTwoPartPromptType(taskType)) {
            return splitPromptAndRest(bodyEl, 2);
        }

        if (isOnePartPromptType(taskType)) {
            return splitPromptAndRest(bodyEl, 1);
        }

        return new SplitResult(normalizeBlock(mergedText), "", "");
    }

    /**
     * body = formulation + questions
     * probtext = taskText
     */
    private boolean isBodyPromptWithExternalTextType(String taskType) {
        return "2".equals(taskType)
                || "3".equals(taskType)
                || "10".equals(taskType)
                || "11".equals(taskType)
                || "12".equals(taskType);
    }

    /**
     * первые 2 p = formulation
     * остальные = questions
     */
    private boolean isTwoPartPromptType(String taskType) {
        return "5".equals(taskType) || "6".equals(taskType);
    }

    /**
     * первый p = formulation
     * остальные = questions
     */
    private boolean isOnePartPromptType(String taskType) {
        return "7".equals(taskType)
                || "8".equals(taskType)
                || "9".equals(taskType);
    }

    /**
     * body -> formulation/questions
     * probtext -> taskText
     */
    private SplitResult splitBodyPromptAndQuestions(Element bodyEl, String taskText) {
        if (bodyEl == null) {
            return new SplitResult("", normalizeBlock(taskText), "");
        }

        Element clone = bodyEl.clone();
        clone.select(".solution, .prob_nums, .minor, .prob_answer, .answer").remove();

        Elements ps = clone.select("p");

        List<String> parts = new ArrayList<>();
        for (Element p : ps) {
            String txt = normalizeBlock(cleanText(p.text()));
            if (!txt.isBlank()) {
                parts.add(txt);
            }
        }

        if (parts.isEmpty()) {
            return new SplitResult("", normalizeBlock(taskText), "");
        }

        String formulation = parts.get(0);

        StringBuilder questions = new StringBuilder();
        for (int i = 1; i < parts.size(); i++) {
            if (!parts.get(i).isBlank()) {
                if (!questions.isEmpty()) questions.append("\n\n");
                questions.append(parts.get(i));
            }
        }

        return new SplitResult(
                normalizeBlock(formulation),
                normalizeBlock(taskText),
                normalizeBlock(questions.toString())
        );
    }

    /**
     * flex-table:
     * formulation = верхний текст
     * questions = содержимое таблицы
     */
    private SplitResult splitOgeBodyByFlexTable(Element bodyEl) {
        if (bodyEl == null) {
            return null;
        }

        Element clone = bodyEl.clone();
        Element flexTable = clone.selectFirst(".wrap_flex_table");

        if (flexTable == null) {
            return null;
        }

        Element topClone = clone.clone();
        topClone.select(".wrap_flex_table").remove();
        topClone.select(".wrap_scroll_table").remove();
        topClone.select("p").prepend("\\n");
        topClone.select("br").append("\\n");
        topClone.select(".left_margin").prepend("\\n");

        String formulation = normalizeNewlines(topClone.text());

        StringBuilder questions = new StringBuilder();
        Elements cols = flexTable.select(".wrap_flex_table_col");

        for (Element col : cols) {
            String colName = cleanText(col.select(".col_name").text());
            if (!colName.isBlank()) {
                if (!questions.isEmpty()) questions.append("\n\n");
                questions.append(colName).append(":\n");
            }

            Element colContent = col.selectFirst(".col_content");
            if (colContent != null) {
                Element cc = colContent.clone();
                cc.select("p").prepend("\\n");
                cc.select("br").append("\\n");
                cc.select(".left_margin").prepend("\\n");

                String content = normalizeNewlines(cc.text());
                if (!content.isBlank()) {
                    questions.append(content);
                }
            }
        }

        return new SplitResult(
                normalizeBlock(formulation),
                "",
                normalizeBlock(questions.toString())
        );
    }

    /**
     * первые N блоков = formulation
     * остальные = questions
     */
    private SplitResult splitPromptAndRest(Element bodyEl, int formulationPartsCount) {
        if (bodyEl == null) {
            return new SplitResult("", "", "");
        }

        Element clone = bodyEl.clone();
        clone.select(".solution, .prob_nums, .minor, .prob_answer, .answer").remove();

        Elements ps = clone.select("p");

        List<String> parts = new ArrayList<>();
        for (Element p : ps) {
            String txt = normalizeBlock(cleanText(p.text()));
            if (!txt.isBlank()) {
                parts.add(txt);
            }
        }

        if (parts.isEmpty()) {
            String raw = normalizeBlock(clone.text());
            return new SplitResult(raw, "", "");
        }

        StringBuilder formulation = new StringBuilder();
        StringBuilder questions = new StringBuilder();

        for (int i = 0; i < parts.size(); i++) {
            if (i < formulationPartsCount) {
                if (!formulation.isEmpty()) formulation.append("\n\n");
                formulation.append(parts.get(i));
            } else {
                if (!questions.isEmpty()) questions.append("\n\n");
                questions.append(parts.get(i));
            }
        }

        return new SplitResult(
                normalizeBlock(formulation.toString()),
                "",
                normalizeBlock(questions.toString())
        );
    }

    private String extractInstructionFromBody(Element bodyEl) {
        Element clone = bodyEl.clone();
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

    private String normalizeBlock(String s) {
        if (s == null) return "";
        String t = s.trim();
        t = t.replaceAll("[ \\t]+", " ");
        t = t.replaceAll(" *\n *", "\n");
        t = t.replaceAll("\n{3,}", "\n\n");
        return t.trim();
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

    private record TaskData(
            Long grade,
            String externalId,
            String mergedText,

            String taskTextRaw,
            String answer,
            String explanation,
            String taskType,
            Element bodyEl
    ) {}
    private String extractTaskType(Element numsEl) {
        if (numsEl == null) return null;

        String txt = numsEl.text();
        if (txt == null || txt.isBlank()) return null;

        txt = txt.replace('\u00A0', ' ').trim();

        Matcher m1 = TYPE_PATTERN.matcher(txt);
        if (m1.find()) {
            return m1.group(1);
        }

        Matcher m2 = OGE_D_PATTERN.matcher(txt);
        if (m2.find()) {
            int raw = Integer.parseInt(m2.group(1));
            if (raw >= 16) {
                return String.valueOf(raw - 6);
            }
        }

        return null;
    }
    private record SplitResult(String formulation, String taskText, String questions) {}
}