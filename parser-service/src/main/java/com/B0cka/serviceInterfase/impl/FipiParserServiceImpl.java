package com.B0cka.serviceInterfase.impl;

import com.B0cka.common.dto.FipiImageDto;
import com.B0cka.common.dto.FipiImageKind;
import com.B0cka.common.dto.FipiLoadRequestDto;
import com.B0cka.common.dto.FipiTaskDto;
import com.B0cka.serviceInterfase.FipiParserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.openqa.selenium.*;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class FipiParserServiceImpl implements FipiParserService {

    private static final String DEFAULT_FIPI_URL =
            "https://ege.fipi.ru/bank/index.php?proj=AF0ED3F2557F8FFC4C06F80B6803FD26";

    private static final java.util.regex.Pattern TASK_NUMBER_PATTERN =
            java.util.regex.Pattern.compile(
                    "Задание\\s*№\\s*\\d+",
                    java.util.regex.Pattern.CASE_INSENSITIVE
            );

    private final FirefoxDriverFactory driverFactory;

    @Value("${HEADLESS:true}")
    boolean HEADLESS;
    @Override
    public List<FipiTaskDto> loadTasks(FipiLoadRequestDto request) {
        List<FipiTaskDto> result = new ArrayList<>();

        String targetUrl = (request.getProjectUrl() == null || request.getProjectUrl().isBlank())
                ? DEFAULT_FIPI_URL
                : request.getProjectUrl();

        int maxPages = (request.getMaxPages() == null || request.getMaxPages() <= 0)
                ? 3
                : request.getMaxPages();

        int startPage = (request.getStartPage() == null || request.getStartPage() < 1)
                ? 1
                : request.getStartPage();

        WebDriver driver = driverFactory.create();
        WebDriverWait wait = new WebDriverWait(driver, Duration.ofSeconds(20));

        try {
            driver.get(targetUrl);
            wait.until(ExpectedConditions.presenceOfElementLocated(By.id("questions_container")));

            // Мотаем до startPage
            int currentPage = 1;
            while (currentPage < startPage) {
                if (!goToPage(driver, currentPage + 1, wait)) {
                    log.warn("FIPI-RUS: не удалось домотать до страницы {}, остановились на {}",
                            startPage, currentPage);
                    return result;
                }
                currentPage++;
            }

            int parsedPages = 0;
            while (parsedPages < maxPages) {
                log.info("FIPI-RUS: страница {}", currentPage);
                long startTime = System.currentTimeMillis();

                switchToQuestionsContext(driver, wait);

                List<WebElement> blocks = driver.findElements(By.className("qblock"));
                log.info("FIPI-RUS: найдено блоков на странице {}: {}", currentPage, blocks.size());

                String pendingSharedText = null;

                for (WebElement block : blocks) {
                    try {
                        String rawId = block.getAttribute("id");
                        String externalId = rawId != null && rawId.startsWith("q")
                                ? rawId.substring(1)
                                : rawId;

                        // Блок без id — это текст для заданий
                        if (externalId == null || externalId.isBlank()) {
                            String sharedText = extractQuestionTextPreserveLines(block);

                            if (sharedText != null && !sharedText.isBlank()
                                    && !"[Текст пустой]".equals(sharedText)) {

                                // Вырезаем "Прочитайте текст и выполните задания."
                                sharedText = removeReadTextInstruction(sharedText);

                                if (!sharedText.isBlank()) {
                                    pendingSharedText = normalizeBlock(sharedText);
                                    log.info("FIPI-RUS shared context captured, length={}",
                                            pendingSharedText.length());
                                }
                            }
                            continue;
                        }

                        // Блок с id — задание
                        ParsedFipiTask parsed = parseFipiTask(block);

                        if (parsed.externalId() == null || parsed.externalId().isBlank()) {
                            log.warn("FIPI-RUS SKIP (no externalId)");
                            continue;
                        }

                        String finalTaskText = parsed.taskText();
                        String finalFormulation = parsed.formulation();

                        // Если в hint есть "Задание №X" — берём pendingSharedText как taskText
                        String hintText = getHintText(block);
                        boolean isNumberedTask = hintText != null &&
                                TASK_NUMBER_PATTERN.matcher(hintText).find();

                        if (isNumberedTask && pendingSharedText != null) {
                            // taskText = последний накопленный текст
                            finalTaskText = pendingSharedText;
                            // formulation = то что в самом задании (без общего текста)
                            finalFormulation = parsed.formulation();
                            // НЕ сбрасываем pendingSharedText — следующие задания тоже используют тот же текст
                            log.info("FIPI-RUS: задание с номером '{}', прикрепляем общий текст", hintText);

                        } else if (pendingSharedText != null) {
                            // Старая логика для обычных блоков
                            if (finalTaskText == null || finalTaskText.isBlank()) {
                                finalTaskText = pendingSharedText;
                            } else {
                                finalTaskText = pendingSharedText + "\n\n" + finalTaskText;
                            }
                            pendingSharedText = null;
                        }

                        // Extract questionHtml before leaving iframe
                        String questionHtml = block.getAttribute("outerHTML");

                        // Extract images from this block
                        List<FipiImageDto> images = extractImagesFromBlock(block, externalId);

                        FipiTaskDto dto = FipiTaskDto.builder()
                                .grade(request.getGrade())
                                .subject(request.getSubject())
                                .externalId(parsed.externalId())
                                .formulation(finalFormulation == null ? "" : finalFormulation)
                                .taskText(finalTaskText == null ? "" : finalTaskText)
                                .questions(parsed.questions())
                                .answer(null)
                                .taskType("FIPI")
                                .solutionHtml(null)
                                .source("FIPI")
                                .questionHtml(questionHtml)
                                .images(images)
                                .build();

                        result.add(dto);

                    } catch (Exception e) {
                        log.error("Ошибка при чтении блока FIPI-RUS HTML: {}", e.getMessage(), e);
                    }
                }

                long duration = (System.currentTimeMillis() - startTime) / 1000;
                log.info("FIPI-RUS: страница {} обработана за {} сек.", currentPage, duration);

                driver.switchTo().defaultContent();

                parsedPages++;
                if (parsedPages >= maxPages) {
                    log.info("FIPI-RUS: достигнут лимит страниц {}", maxPages);
                    break;
                }

                if (!goToPage(driver, currentPage + 1, wait)) {
                    log.info("FIPI-RUS: кнопка страницы {} не найдена, парсинг завершён", currentPage + 1);
                    break;
                }
                currentPage++;
            }

        } catch (Exception e) {
            log.error("Ошибка в процессе парсинга ФИПИ-РУС", e);
        } finally {
            try {
                driver.quit();
            } catch (Exception ignored) {
            }
        }

        log.info("FIPI-RUS: всего задач собрано {}", result.size());
        return result;
    }

    private FipiTaskDto buildTaskDto(FipiLoadRequestDto request, ParsedFipiTask parsed) {
        return FipiTaskDto.builder()
                .grade(request.getGrade())
                .subject(request.getSubject())
                .externalId(parsed.externalId())
                .formulation(parsed.formulation())
                .taskText(parsed.taskText())
                .questions(parsed.questions())
                .answer(null)
                .taskType("FIPI")
                .solutionHtml(null)
                .source("FIPI")
                .build();
    }

    private ParsedFipiTask parseFipiTask(WebElement block) {
        String rawId = block.getAttribute("id");
        String externalId = rawId != null && rawId.startsWith("q") ? rawId.substring(1) : rawId;

        String hint = "";
        try {
            WebElement hintEl = block.findElement(By.cssSelector("div.hint"));
            hint = cleanText(hintEl.getText());
        } catch (NoSuchElementException ignored) {
        }

        // 1. Сначала задачи с distractors-table
        ParsedFipiTask distractorTask = parseWithDistractorsTable(block, externalId, hint);
        if (distractorTask != null) {
            return distractorTask;
        }

        // 2. Потом matching-таблицы с двумя колонками
        ParsedFipiTask matchingTask = parseWithMatchingColumns(block, externalId, hint);
        if (matchingTask != null) {
            return matchingTask;
        }

        // 3. Потом inner-table обычного вида
        ParsedFipiTask innerTableTask = parseWithInnerQuestionTable(block, externalId, hint);
        if (innerTableTask != null) {
            return innerTableTask;
        }

        // 4. Потом обычный text split
        String fullText = extractQuestionTextPreserveLines(block);

        String formulation = normalizeBlock(fullText);
        String taskText = "";
        String questions = "";

        List<String> lines = splitMeaningfulLines(fullText);

        if (!lines.isEmpty()) {
            StringBuilder left = new StringBuilder();
            StringBuilder right = new StringBuilder();

            boolean bodyStarted = false;

            for (String line : lines) {
                if (!bodyStarted && looksLikeTaskBody(line)) {
                    bodyStarted = true;
                }

                if (bodyStarted) {
                    if (!right.isEmpty()) right.append("\n");
                    right.append(line);
                } else {
                    if (!left.isEmpty()) left.append("\n");
                    left.append(line);
                }
            }

            if (!left.isEmpty() && !right.isEmpty()) {
                formulation = left.toString().trim();
                questions = right.toString().trim();
            }
        }

        return new ParsedFipiTask(
                externalId,
                hint,
                normalizeBlock(formulation),
                normalizeBlock(taskText),
                normalizeBlock(questions)
        );
    }

    /**
     * Кейс с вариантами ответов в distractors-table
     */
    private ParsedFipiTask parseWithDistractorsTable(WebElement block, String externalId, String hint) {
        try {
            WebElement distractorsTable = block.findElement(By.cssSelector("table.distractors-table"));

            String fullText = extractQuestionTextPreserveLines(block);

            List<WebElement> rows = distractorsTable.findElements(By.cssSelector("tr.active-distractor"));
            StringBuilder questions = new StringBuilder();

            for (WebElement row : rows) {
                String rowText = normalizeBlock(row.getText());
                if (!rowText.isBlank()) {
                    if (!questions.isEmpty()) questions.append("\n");
                    questions.append(rowText);
                }
            }

            String formulation = fullText;

            if (!questions.isEmpty()) {
                String firstQuestionLine = questions.toString().split("\n")[0];
                int idx = fullText.indexOf(firstQuestionLine);
                if (idx > 0) {
                    formulation = fullText.substring(0, idx).trim();
                }
            }

            return new ParsedFipiTask(
                    externalId,
                    hint,
                    normalizeBlock(formulation),
                    "",
                    normalizeBlock(questions.toString())
            );

        } catch (NoSuchElementException e) {
            return null;
        }
    }

    /**
     * Matching-таблица: слева блок А/Б/В, справа блок 1/2/3
     */
    private ParsedFipiTask parseWithMatchingColumns(WebElement block, String externalId, String hint) {
        try {
            WebElement outerCell = block.findElement(By.cssSelector("td.cell_0"));
            String fullText = extractQuestionTextPreserveLines(block);

            List<WebElement> innerTables = outerCell.findElements(By.cssSelector("table[cellpadding='3']"));
            if (innerTables.size() < 2) {
                return null;
            }

            String left = normalizeBlock(innerTables.get(0).getText());
            String right = normalizeBlock(innerTables.get(1).getText());

            if (left.isBlank() || right.isBlank()) {
                return null;
            }

            String questions = right;
            String taskText = left;
            String formulation = fullText;

            List<String> leftLines = splitMeaningfulLines(left);
            if (!leftLines.isEmpty()) {
                String firstLeftLine = leftLines.get(0);
                int idx = fullText.indexOf(firstLeftLine);
                if (idx > 0) {
                    formulation = fullText.substring(0, idx).trim();
                }
            }

            return new ParsedFipiTask(
                    externalId,
                    hint,
                    normalizeBlock(formulation),
                    normalizeBlock(taskText),
                    normalizeBlock(questions)
            );

        } catch (NoSuchElementException e) {
            return null;
        }
    }

    /**
     * Кейс inner-table с обычным списком предложений/вариантов
     */
    private ParsedFipiTask parseWithInnerQuestionTable(WebElement block, String externalId, String hint) {
        try {
            WebElement outerCell = block.findElement(By.cssSelector("td.cell_0"));
            WebElement innerTable = outerCell.findElement(By.cssSelector("table[cellpadding='3']"));

            String fullText = extractQuestionTextPreserveLines(block);
            String rawInnerTableText = normalizeBlock(innerTable.getText());

            if (rawInnerTableText.isBlank()) {
                return null;
            }

            // matching-таблицу здесь не обрабатываем
            boolean isMatchingTable =
                    rawInnerTableText.contains("ГРАММАТИЧЕСКИЕ ОШИБКИ") &&
                            rawInnerTableText.contains("ПРЕДЛОЖЕНИЯ");

            if (isMatchingTable) {
                return null;
            }

            String questionsText = rawInnerTableText;
            String formulation = fullText;

            List<String> qLines = splitMeaningfulLines(questionsText);
            if (!qLines.isEmpty()) {
                String firstQuestionLine = qLines.get(0);
                int idx = fullText.indexOf(firstQuestionLine);

                if (idx > 0) {
                    formulation = fullText.substring(0, idx).trim();
                } else {
                    List<String> lines = splitMeaningfulLines(fullText);
                    if (!lines.isEmpty()) {
                        formulation = lines.get(0);
                    }
                }
            }

            return new ParsedFipiTask(
                    externalId,
                    hint,
                    normalizeBlock(formulation),
                    "",
                    normalizeBlock(questionsText)
            );

        } catch (NoSuchElementException e) {
            return null;
        }
    }

    private String extractQuestionTextPreserveLines(WebElement block) {
        try {
            WebElement cell0 = block.findElement(By.className("cell_0"));
            String text = cell0.getText();

            if (text == null || text.isBlank()) {
                return "[Текст пустой]";
            }

            text = text.replace("Свернуть", "")
                    .replace("Развернуть", "")
                    .replace("Показать", "")
                    .replace("Скрыть", "")
                    .replace("\r", "")
                    .trim();

            return text.isBlank() ? "[Текст пустой]" : text;
        } catch (NoSuchElementException e) {
            String text = block.getText();
            if (text == null || text.isBlank()) {
                return "[Текст пустой]";
            }
            return text.replace("\r", "").trim();
        }
    }

    private List<String> splitMeaningfulLines(String text) {
        List<String> result = new ArrayList<>();
        if (text == null || text.isBlank()) return result;

        String[] rawLines = text.split("\n");
        for (String raw : rawLines) {
            String line = normalizeBlock(raw);
            if (!line.isBlank()) {
                result.add(line);
            }
        }
        return result;
    }

    private boolean looksLikeTaskBody(String line) {
        if (line == null || line.isBlank()) return false;

        String trimmed = line.trim();
        String lower = trimmed.toLowerCase();

        if (lower.startsWith("на месте")
                || lower.startsWith("в котором")
                || lower.startsWith("в которых")
                || lower.startsWith("в предложении")
                || lower.startsWith("в предложениях")
                || lower.startsWith("из приведённых")
                || lower.startsWith("из приведенных")
                || lower.startsWith("в тексте")) {
            return false;
        }

        if (trimmed.contains("(1)") || trimmed.contains("(2)") || trimmed.contains("(3)")) {
            return true;
        }

        boolean instructionLike =
                lower.startsWith("расставьте") ||
                        lower.startsWith("укажите") ||
                        lower.startsWith("определите") ||
                        lower.startsWith("отредактируйте") ||
                        lower.startsWith("выпишите") ||
                        lower.startsWith("найдите") ||
                        lower.startsWith("раскройте") ||
                        lower.startsWith("вставьте") ||
                        lower.startsWith("выберите");

        return !instructionLike;
    }

    private void switchToQuestionsContext(WebDriver driver, WebDriverWait wait) {
        driver.switchTo().defaultContent();
        List<WebElement> frames = driver.findElements(By.id("questions_container"));
        if (!frames.isEmpty()) {
            driver.switchTo().frame(frames.get(0));
            try {
                wait.until(ExpectedConditions.presenceOfElementLocated(By.className("qblock")));
            } catch (Exception ignored) {
            }
        } else {
            log.warn("FIPI: фрейм questions_container не найден, ищем в корне...");
        }
    }

    private String normalizeBlock(String s) {
        if (s == null) return "";
        String t = s
                .replace("\u00AD", "")
                .replace("\u00A0", " ")
                .replace("\u200B", "")
                .replace("\r", "")
                .trim();

        t = t.replaceAll("[ \\t]+", " ");
        t = t.replaceAll(" *\n *", "\n");
        t = t.replaceAll("\n{3,}", "\n\n");

        return t.trim();
    }

    private String cleanText(String text) {
        if (text == null) return "";
        return text
                .replace("\u00AD", "")
                .replace("\u00A0", " ")
                .replace("\u200B", "")
                .trim();
    }

    private record ParsedFipiTask(
            String externalId,
            String hint,
            String formulation,
            String taskText,
            String questions
    ) {}


    /**
     * Вырезает "Прочитайте текст и выполните задания." из текста
     */
    private String removeReadTextInstruction(String text) {
        if (text == null) return "";
        return text
                .replaceAll("(?i)Прочитайте\\s+текст\\s+и\\s+выполните\\s+задания\\.?\\s*", "")
                .trim();
    }

    /**
     * Достаём текст из div.hint блока
     */
    private String getHintText(WebElement block) {
        try {
            WebElement hintEl = block.findElement(By.cssSelector("div.hint"));
            return cleanText(hintEl.getText());
        } catch (NoSuchElementException e) {
            return null;
        }
    }
}