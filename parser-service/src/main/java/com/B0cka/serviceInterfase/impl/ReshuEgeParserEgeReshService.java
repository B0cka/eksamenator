package com.B0cka.serviceInterfase.impl;

import com.B0cka.common.dto.FipiTaskDto;
import com.B0cka.serviceInterfase.ParserEgeReshService;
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
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Slf4j
public class ReshuEgeParserEgeReshService implements ParserEgeReshService {

    @Value("${application.COOK.name}")
    private String COOKIES;

    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";

    private static final Pattern TYPE_PATTERN = Pattern.compile("Тип[\\s\\u00A0]+(\\d+)");

    /**
     * Типы, где body состоит из:
     * 1) первой инструкции
     * 2) остального задания
     */
    private static final Set<String> PROMPT_AND_REST_TYPES = Set.of(
            "5", "6", "7", "15", "17", "18", "19", "20", "21"
    );

    @Override
    public List<FipiTaskDto> parseEgeTasks(List<String> urls, String subjectName) {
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

                boolean hasContent =
                        (t.formulation != null && !t.formulation.isBlank()) ||
                                (t.taskText != null && !t.taskText.isBlank()) ||
                                (t.questions != null && !t.questions.isBlank());

                if (!hasContent) continue;

                FipiTaskDto entity = FipiTaskDto.builder()
                        .source("RESHU")
                        .grade(11L)
                        .subject(subjectName)
                        .externalId(t.externalId)
                        .taskType(t.taskType)
                        .formulation(t.formulation)
                        .taskText(t.taskText)
                        .questions(t.questions)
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

        String blockId = block.id();
        String num = blockId.replace("maindiv", "");

        String formulation = "";
        String bodyTaskText = "";
        String questions = "";

        Element bodyEl = doc.selectFirst("#body" + num);
        if (bodyEl == null) {
            bodyEl = block.selectFirst("#body" + num);
        }

        if (bodyEl != null) {
            BodyParts bodyParts;

            if (taskType != null && PROMPT_AND_REST_TYPES.contains(taskType)) {
                bodyParts = extractPromptAndRest(bodyEl);
            } else {
                bodyParts = extractStructuredBodyParts(bodyEl);
            }

            formulation = bodyParts.formulation();
            bodyTaskText = bodyParts.taskText();
            questions = bodyParts.questions();
        }

        // отдельный текст задания (если вынесен в probtext)
        String taskText = "";
        if (externalId != null && !externalId.isBlank() && !"???".equals(externalId)) {
            Element ctx = block.selectFirst("#text" + externalId + " .pbody");
            if (ctx == null) ctx = block.selectFirst("#text" + externalId);
            if (ctx == null) ctx = doc.selectFirst("#text" + externalId + " .pbody");
            if (ctx == null) ctx = doc.selectFirst("#text" + externalId);
            taskText = extractNiceText(ctx);
        }

        if (taskText.isBlank()) taskText = extractNiceText(block.selectFirst(".probtext[data-text_id] .pbody"));
        if (taskText.isBlank()) taskText = extractNiceText(block.selectFirst(".probtext[data-text_id]"));
        if (taskText.isBlank()) taskText = extractNiceText(block.selectFirst(".probtext .pbody"));
        if (taskText.isBlank()) taskText = extractNiceText(block.selectFirst(".probtext"));

        if (taskText.isBlank()) {
            taskText = bodyTaskText;
        }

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

        TaskData rawData = new TaskData(
                externalId,
                formulation,
                taskText,
                questions,
                answer,
                explanation,
                taskType
        );

        return normalizeByTaskType(rawData);
    }

    /**
     * Для типов 5,6,7,15,17,18,19,20,21:
     * первый абзац = formulation
     * остальное = questions
     */
    private BodyParts extractPromptAndRest(Element bodyEl) {
        if (bodyEl == null) return new BodyParts("", "", "");

        Element clone = bodyEl.clone();
        clone.select(".solution, .prob_nums, .minor, .prob_answer, .answer").remove();
        clone.select(".probtext").remove();

        Elements ps = clone.select("p");

        List<String> parts = new ArrayList<>();
        for (Element p : ps) {
            String text = normalizeBlock(cleanText(p.text()));
            if (!text.isBlank()) {
                parts.add(text);
            }
        }

        if (parts.isEmpty()) {
            String raw = normalizeNewlines(clone.text());
            return new BodyParts(raw, "", "");
        }

        String formulation = parts.get(0);

        StringBuilder rest = new StringBuilder();
        for (int i = 1; i < parts.size(); i++) {
            if (!parts.get(i).isBlank()) {
                if (!rest.isEmpty()) rest.append("\n\n");
                rest.append(parts.get(i));
            }
        }

        return new BodyParts(
                formulation.trim(),
                "",
                rest.toString().trim()
        );
    }

    /**
     * Для сложных типов:
     * formulation = короткая инструкция
     * taskText = промежуточный блок (A), Б)... / заголовки)
     * questions = список 1), 2), 3)...
     */
    private BodyParts extractStructuredBodyParts(Element bodyEl) {
        String raw = extractBodyText(bodyEl);

        if (raw.isBlank()) {
            return new BodyParts("", "", "");
        }

        String[] lines = raw.split("\n");

        StringBuilder formulation = new StringBuilder();
        StringBuilder taskText = new StringBuilder();
        StringBuilder questions = new StringBuilder();

        boolean taskTextStarted = false;
        boolean questionsStarted = false;

        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.isBlank()) continue;

            boolean isLetterBlock =
                    trimmed.matches("^[A-ZА-ЯЁ]\\)\\s*.*") ||
                            trimmed.equalsIgnoreCase("ПРЕДЛОЖЕНИЯ") ||
                            trimmed.equalsIgnoreCase("ГРАММАТИЧЕСКИЕ ОШИБКИ") ||
                            trimmed.equalsIgnoreCase("ИЗОБРАЗИТЕЛЬНО-ВЫРАЗИТЕЛЬНЫЕ") ||
                            trimmed.equalsIgnoreCase("СРЕДСТВА ЯЗЫКА") ||
                            trimmed.equalsIgnoreCase("ИЗОБРАЗИТЕЛЬНО-ВЫРАЗИТЕЛЬНЫЕ СРЕДСТВА ЯЗЫКА") ||
                            trimmed.equalsIgnoreCase("ПРЕДЛОЖЕНИЯ ИЗ ТЕКСТА");

            boolean isNumericOptions = trimmed.matches("^1[\\)\\.]\\s*.*");

            if (!questionsStarted && isNumericOptions) {
                questionsStarted = true;
                taskTextStarted = true;
            } else if (!taskTextStarted && isLetterBlock) {
                taskTextStarted = true;
            }

            if (questionsStarted) {
                questions.append(trimmed).append("\n");
            } else if (taskTextStarted) {
                taskText.append(trimmed).append("\n");
            } else {
                formulation.append(trimmed).append("\n");
            }
        }

        return new BodyParts(
                formulation.toString().trim(),
                taskText.toString().trim(),
                questions.toString().trim()
        );
    }

    /**
     * Нормализация в зависимости от типа задания
     */
    private TaskData normalizeByTaskType(TaskData t) {
        if (t == null || t.taskType == null) return t;

        String formulation = normalizeBlock(t.formulation);
        String taskText = normalizeBlock(t.taskText);
        String questions = normalizeBlock(t.questions);

        switch (t.taskType) {
            // текстовые задания
            case "1", "2", "3", "23", "24", "25", "26" -> {
                return new TaskData(
                        t.externalId,
                        formulation,
                        taskText,
                        questions,
                        t.answer,
                        t.explanation,
                        t.taskType
                );
            }

            // matching / двойные блоки
            case "8", "22" -> {
                return new TaskData(
                        t.externalId,
                        formulation,
                        taskText,
                        questions,
                        t.answer,
                        t.explanation,
                        t.taskType
                );
            }

            // prompt + rest
            case "5", "6", "7", "15", "17", "18", "19", "20", "21" -> {
                return new TaskData(
                        t.externalId,
                        formulation,
                        "",
                        questions,
                        t.answer,
                        t.explanation,
                        t.taskType
                );
            }

            // короткие задания с вариантами
            case "4", "9", "10", "11", "12", "13", "14", "16" -> {
                return new TaskData(
                        t.externalId,
                        formulation,
                        "",
                        questions,
                        t.answer,
                        t.explanation,
                        t.taskType
                );
            }

            default -> {
                return new TaskData(
                        t.externalId,
                        formulation,
                        taskText,
                        questions,
                        t.answer,
                        t.explanation,
                        t.taskType
                );
            }
        }
    }

    private String extractBodyText(Element bodyEl) {
        if (bodyEl == null) return "";

        Element clone = bodyEl.clone();
        clone.select(".solution, .prob_nums, .minor, .prob_answer, .answer").remove();
        clone.select(".probtext").remove();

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

    private record BodyParts(String formulation, String taskText, String questions) {}

    private record TaskData(
            String externalId,
            String formulation,
            String taskText,
            String questions,
            String answer,
            String explanation,
            String taskType
    ) {}
}