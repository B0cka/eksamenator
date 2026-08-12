package com.B0cka.serviceInterfase.impl;

import com.B0cka.common.dto.FipiAnswerType;
import com.B0cka.common.dto.FipiLoadRequestDto;
import com.B0cka.common.dto.FipiTaskDto;
import com.B0cka.serviceInterfase.FipiParserService;
import io.github.bonigarcia.wdm.WebDriverManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Парсер заданий по РУССКОМУ ЯЗЫКУ из открытого банка ФИПИ (ЕГЭ).
 *
 * Архитектура повторяет FipiMathParserServiceImpl, но без мат. формул и картинок:
 *  1. Снимаем innerHTML iframe questions_container одной строкой на страницу
 *     (DDoS-Guard: простой Jsoup.connect не сработает, нужна живая сессия).
 *  2. Парсим Jsoup'ом офлайн — работаем с Element'ами как с обычным DOM.
 *  3. Для каждого qblock:
 *     - questionHtml — ОЧИЩЕННЫЙ HTML ВСЕГО блока (включая distractors-table,
 *       matching-таблицы и т.д.) с СОХРАНЕНИЕМ выделений (b, strong, em, i, u,
 *       span.style, font). Это главное поле для фронта.
 *     - formulation — плоский текст вопроса (cell_0) с markdown-маркерами
 *       выделений: **bold**, _italic_, __underline__.
 *     - taskText — плоский текст общего контекста (для заданий 1-3, 20-27).
 *       НЕ дублирует formulation. Заполняется только из shared-блока.
 *     - questions — плоский текст вариантов/списка, с markdown-маркерами.
 *  4. Сквозная логика "общего текста": блок БЕЗ id перед заданиями с пометкой
 *     "Задание №N" в hint — кладётся в taskText, не сбрасывается до следующего
 *     "общего" блока. Критично для заданий 1-3, 20-27 (27 — сочинение), где
 *     несколько заданий ссылаются на один и тот же текст.
 *     ВАЖНО: и HTML, и плоская версия общего текста прикрепляются ко ВСЕМ
 *     следующим пронумерованным заданиям — фронт видит и текст, и выделения.
 *  5. Тип ответа (answerType) определяется по структуре формы checkform{externalId}
 *     так же, как в math-парсере: SHORT_ANSWER / MULTI_CHOICE / MATCHING /
 *     OPEN_ANSWER / UNKNOWN.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class FipiParserServiceImpl implements FipiParserService {

    private static final String DEFAULT_FIPI_URL =
            "https://ege.fipi.ru/bank/index.php?proj=AF0ED3F2557F8FFC4C06F80B6803FD26";

    private static final String FIPI_BASE_URL = "https://ege.fipi.ru/bank/";

    private static final int DEFAULT_MAX_PAGES = 3;
    private static final long RENDER_SETTLE_MS = 500;

    /** Паттерн "Задание №N" в div.hint — признак того, что задание пронумерованное
     *  и к нему нужно прикрепить общий текст от предыдущего shared-блока. */
    private static final Pattern TASK_NUMBER_PATTERN = Pattern.compile(
            "Задание\\s*№\\s*\\d+", Pattern.CASE_INSENSITIVE
    );

    private final FirefoxDriverFactory driverFactory;

    @Value("${HEADLESS:true}")
    boolean headless;

    @Override
    public List<FipiTaskDto> loadTasks(FipiLoadRequestDto request) {
        List<FipiTaskDto> result = new ArrayList<>();

        String targetUrl = (request.getProjectUrl() == null || request.getProjectUrl().isBlank())
                ? DEFAULT_FIPI_URL
                : request.getProjectUrl();

        int maxPages = (request.getMaxPages() == null || request.getMaxPages() <= 0)
                ? DEFAULT_MAX_PAGES
                : request.getMaxPages();

        int startPage = (request.getStartPage() == null || request.getStartPage() < 1)
                ? 1
                : request.getStartPage();

        WebDriverManager.chromedriver().setup();

        WebDriver driver = driverFactory.create();
        driver.manage().timeouts().scriptTimeout(Duration.ofSeconds(30));
        WebDriverWait wait = new WebDriverWait(driver, Duration.ofSeconds(20));

        try {
            driver.get(targetUrl);
            wait.until(ExpectedConditions.presenceOfElementLocated(By.id("questions_container")));

            int currentPage = 1;
            while (currentPage < startPage) {
                if (!goToPage(driver, currentPage + 1)) {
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

                String pageHtml = grabQuestionsHtml(driver, wait);
                if (pageHtml == null) {
                    log.error("FIPI-RUS: не удалось снять HTML страницы {}, стоп", currentPage);
                    break;
                }

                List<FipiTaskDto> pageTasks = parsePageHtml(pageHtml, request);
                result.addAll(pageTasks);

                long duration = (System.currentTimeMillis() - startTime) / 1000;
                log.info("FIPI-RUS: страница {} — {} заданий за {} сек.",
                        currentPage, pageTasks.size(), duration);

                parsedPages++;
                if (parsedPages >= maxPages) {
                    log.info("FIPI-RUS: достигнут лимит страниц {}", maxPages);
                    break;
                }

                if (!goToPage(driver, currentPage + 1)) {
                    log.info("FIPI-RUS: кнопка страницы {} не найдена, парсинг завершён", currentPage + 1);
                    break;
                }
                currentPage++;
            }

        } catch (Exception e) {
            log.error("FIPI-RUS: ошибка в процессе парсинга", e);
        } finally {
            try {
                driver.quit();
            } catch (Exception ignored) {
            }
        }

        log.info("FIPI-RUS: всего задач собрано {}", result.size());
        return result;
    }

    // ─────────────────────────────────────────────
    //  Selenium: съём HTML, пагинация
    // ─────────────────────────────────────────────

    private String grabQuestionsHtml(WebDriver driver, WebDriverWait wait) {
        try {
            wait.until(d -> readFirstQblockId(d) != null);
        } catch (TimeoutException e) {
            log.error("FIPI-RUS: блоки .qblock так и не появились");
            return null;
        }
        sleep(RENDER_SETTLE_MS);

        return (String) ((JavascriptExecutor) driver).executeScript(
                "var fr = document.getElementById('questions_container');" +
                        "var doc = (fr && fr.contentDocument) ? fr.contentDocument : document;" +
                        "return doc.body ? doc.body.innerHTML : null;"
        );
    }

    private String readFirstQblockId(WebDriver driver) {
        try {
            Object id = ((JavascriptExecutor) driver).executeScript(
                    "var fr = document.getElementById('questions_container');" +
                            "var doc = (fr && fr.contentDocument) ? fr.contentDocument : document;" +
                            "var q = doc.querySelector('div.qblock[id]');" +
                            "return q ? q.id : null;"
            );
            return id == null ? null : id.toString();
        } catch (Exception e) {
            return null;
        }
    }

    private boolean goToPage(WebDriver driver, int pageNum) {
        driver.switchTo().defaultContent();

        List<WebElement> buttons;
        try {
            new WebDriverWait(driver, Duration.ofSeconds(5)).until(d -> {
                List<WebElement> found = d.findElements(
                        By.xpath("//li[contains(@class, 'button') and @p='" + pageNum + "']"));
                return !found.isEmpty();
            });
            buttons = driver.findElements(
                    By.xpath("//li[contains(@class, 'button') and @p='" + pageNum + "']"));
        } catch (TimeoutException e) {
            log.warn("FIPI-RUS: кнопка страницы {} не появилась за 5 сек", pageNum);
            return false;
        }

        if (buttons.isEmpty()) {
            return false;
        }

        String firstIdBefore = readFirstQblockId(driver);

        WebElement nextButton = buttons.get(0);
        JavascriptExecutor js = (JavascriptExecutor) driver;
        js.executeScript("arguments[0].scrollIntoView({block: 'center'});", nextButton);
        js.executeScript("arguments[0].click();", nextButton);

        try {
            new WebDriverWait(driver, Duration.ofSeconds(10)).until(d -> {
                String id = readFirstQblockId(d);
                return id != null && !id.equals(firstIdBefore);
            });
        } catch (TimeoutException e) {
            log.warn("FIPI-RUS: контент не сменился за 10 сек после клика на страницу {}", pageNum);
        }
        return true;
    }

    // ─────────────────────────────────────────────
    //  Jsoup: разбор снятого HTML
    // ─────────────────────────────────────────────

    private List<FipiTaskDto> parsePageHtml(String html, FipiLoadRequestDto request) {
        List<FipiTaskDto> tasks = new ArrayList<>();

        Document doc = Jsoup.parse(html, FIPI_BASE_URL);

        Elements blocks = doc.select("div.qblock");
        log.info("FIPI-RUS: найдено блоков: {}", blocks.size());

        // Сквозной "общий текст" для заданий 1-3, 20-27.
        String pendingSharedText = null;
        String pendingSharedQuestionHtml = null;

        for (Element block : blocks) {
            String rawId = block.id();

            // ── Блок без id — общий текст (например, "Прочитайте текст…") ──
            if (rawId == null || rawId.isBlank()) {
                SharedContext ctx = extractSharedContext(block);
                if (ctx != null) {
                    pendingSharedText = ctx.text;
                    pendingSharedQuestionHtml = ctx.html;
                    log.info("FIPI-RUS shared context captured, textLen={}, htmlLen={}",
                            pendingSharedText.length(),
                            pendingSharedQuestionHtml == null ? 0 : pendingSharedQuestionHtml.length());
                }
                continue;
            }

            if (!rawId.startsWith("q") || rawId.length() < 2) {
                continue;
            }
            String externalId = rawId.substring(1);

            try {
                ParsedRusTask parsed = parseTaskBlock(block);
                if (parsed == null) {
                    continue;
                }

                String hintText = getHintText(block);
                boolean isNumberedTask = hintText != null &&
                        TASK_NUMBER_PATTERN.matcher(hintText).find();

                String finalTaskText = parsed.taskText;
                String finalQuestionHtml = parsed.questionHtml;

                if (isNumberedTask && pendingSharedText != null) {
                    // Пронумерованное задание (1-3, 20-27) после shared-блока
                    finalTaskText = pendingSharedText;
                    if (pendingSharedQuestionHtml != null && !pendingSharedQuestionHtml.isBlank()) {
                        finalQuestionHtml = pendingSharedQuestionHtml + "\n" + parsed.questionHtml;
                    }
                    log.info("FIPI-RUS: задание с номером '{}', прикрепляем общий текст", hintText);

                } else if (pendingSharedText != null) {
                    // Непронумерованное задание после shared-блока
                    if (finalTaskText == null || finalTaskText.isBlank()) {
                        finalTaskText = pendingSharedText;
                    } else {
                        finalTaskText = pendingSharedText + "\n\n" + finalTaskText;
                    }
                    if (pendingSharedQuestionHtml != null && !pendingSharedQuestionHtml.isBlank()) {
                        finalQuestionHtml = pendingSharedQuestionHtml + "\n" + parsed.questionHtml;
                    }
                    pendingSharedText = null;
                    pendingSharedQuestionHtml = null;
                }

                FipiAnswerType answerType = detectAnswerType(doc, externalId, block);

                // Fallback: если questionHtml пустой, собираем из плоского текста
                if (finalQuestionHtml == null || finalQuestionHtml.isBlank()) {
                    log.warn("FIPI-RUS: questionHtml пуст для externalId={}, делаем fallback", externalId);
                    String fallbackText = (parsed.formulation != null && !parsed.formulation.isBlank())
                            ? parsed.formulation
                            : (finalTaskText != null ? finalTaskText : "");
                    finalQuestionHtml = simpleHtmlFromPlain(fallbackText);
                }

                FipiTaskDto dto = FipiTaskDto.builder()
                        .grade(request.getGrade())
                        .subject(request.getSubject())
                        .externalId(externalId)
                        .formulation(parsed.formulation == null ? "" : parsed.formulation)
                        .taskText(finalTaskText == null ? "" : finalTaskText)
                        .questions(parsed.questions == null ? "" : parsed.questions)
                        .answer(null)
                        .answerType(answerType)
                        .taskType("FIPI")
                        .solutionHtml(null)
                        .source("FIPI")
                        .questionHtml(finalQuestionHtml)
                        .build();

                tasks.add(dto);

            } catch (Exception e) {
                log.error("FIPI-RUS: ошибка разбора блока {}: {}", externalId, e.getMessage(), e);
            }
        }
        return tasks;
    }

    // ─────────────────────────────────────────────
    //  Разбор отдельного qblock
    // ─────────────────────────────────────────────

    private ParsedRusTask parseTaskBlock(Element block) {
        // ── HTML-версия: берём ВЕСЬ блок, чистим СЛУЖЕБНОЕ (минимум) ──
        Element blockCleaned = block.clone();
        cleanServiceNodes(blockCleaned);
        absolutizeImages(blockCleaned);
        String questionHtml = blockCleaned.html().trim();

        // cell_0 = вопрос (для formulation)
        Element cell = block.selectFirst("td.cell_0");
        if (cell == null) {
            cell = block;
        }

        // ── 1. Distractors-table ──
        ParsedRusTask withDistractors = parseWithDistractorsTable(block, cell, questionHtml);
        if (withDistractors != null) {
            return withDistractors;
        }

        // ── 2. Matching-таблица с двумя колонками ──
        ParsedRusTask withMatching = parseWithMatchingColumns(cell, questionHtml);
        if (withMatching != null) {
            return withMatching;
        }

        // ── 3. Inner-table обычного вида ──
        ParsedRusTask withInner = parseWithInnerQuestionTable(cell, questionHtml);
        if (withInner != null) {
            return withInner;
        }

        // ── 4. Обычный текст ──
        return parsePlainText(cell, questionHtml);
    }

    /**
     * Distractors-table: варианты ответов в отдельных строках.
     * taskText = "" (не дублируем formulation).
     */
    private ParsedRusTask parseWithDistractorsTable(Element block, Element cell, String questionHtml) {
        Element distractorsTable = block.selectFirst("table.distractors-table");
        if (distractorsTable == null) {
            return null;
        }

        Element cellForFormulation = cell.clone();
        cellForFormulation.select("table.distractors-table").remove();
        cleanServiceNodes(cellForFormulation);
        absolutizeImages(cellForFormulation);
        String formulation = normalizeBlock(extractPreserveLinesMd(cellForFormulation));

        StringBuilder questions = new StringBuilder();
        Elements rows = distractorsTable.select("tr.active-distractor");
        for (Element row : rows) {
            Element rowClean = row.clone();
            cleanServiceNodes(rowClean);
            String rowText = normalizeBlock(extractPreserveLinesMd(rowClean));
            if (!rowText.isBlank()) {
                if (questions.length() > 0) questions.append("\n");
                questions.append(rowText);
            }
        }

        if (questions.length() == 0) {
            String altVariants = extractVariants(block);
            if (!altVariants.isBlank()) {
                questions.append(altVariants);
            }
        }

        return new ParsedRusTask(
                formulation,
                "",                                    // taskText = "" (не дублируем formulation)
                normalizeBlock(questions.toString()),
                questionHtml
        );
    }

    /**
     * Matching-таблица: слева блок А/Б/В, справа 1/2/3.
     * taskText = "", обе колонки идут в questions.
     */
    private ParsedRusTask parseWithMatchingColumns(Element cell, String questionHtml) {
        Elements innerTables = cell.select("table[cellpadding='3']");
        if (innerTables.size() < 2) {
            return null;
        }

        String left = normalizeBlock(extractPreserveLinesMd(innerTables.get(0)));
        String right = normalizeBlock(extractPreserveLinesMd(innerTables.get(1)));
        if (left.isBlank() || right.isBlank()) {
            return null;
        }

        boolean isMatching =
                right.toUpperCase().contains("ГРАММАТИЧЕСКИЕ") ||
                        right.toUpperCase().contains("ПРЕДЛОЖЕНИЯ") ||
                        left.toUpperCase().contains("ПРЕДЛОЖЕНИЯ");
        if (!isMatching) {
            return null;
        }

        Element cellForFormulation = cell.clone();
        cellForFormulation.select("table[cellpadding='3']").remove();
        cleanServiceNodes(cellForFormulation);
        absolutizeImages(cellForFormulation);
        String formulation = normalizeBlock(extractPreserveLinesMd(cellForFormulation));

        String matchingQuestions = left + "\n" + right;

        return new ParsedRusTask(
                formulation,
                "",                                    // taskText = ""
                normalizeBlock(matchingQuestions),
                questionHtml
        );
    }

    /** Inner-table: обычный список предложений */
    private ParsedRusTask parseWithInnerQuestionTable(Element cell, String questionHtml) {
        Element innerTable = cell.selectFirst("table[cellpadding='3']");
        if (innerTable == null) {
            return null;
        }

        String rawInner = normalizeBlock(extractPreserveLinesMd(innerTable));
        if (rawInner.isBlank()) {
            return null;
        }

        boolean isMatchingTable =
                rawInner.toUpperCase().contains("ГРАММАТИЧЕСКИЕ") &&
                        rawInner.toUpperCase().contains("ПРЕДЛОЖЕНИЯ");
        if (isMatchingTable) {
            return null;
        }

        Element cellForFormulation = cell.clone();
        cellForFormulation.select("table[cellpadding='3']").remove();
        cleanServiceNodes(cellForFormulation);
        absolutizeImages(cellForFormulation);
        String formulation = normalizeBlock(extractPreserveLinesMd(cellForFormulation));

        return new ParsedRusTask(
                formulation,
                "",
                rawInner,
                questionHtml
        );
    }

    /**
     * Обычный текст без таблиц (задания 1-3, 20-27, открытые ответы).
     * taskText = "" (общий текст приклеится позже из pendingSharedText).
     */
    private ParsedRusTask parsePlainText(Element cell, String questionHtml) {
        String fullText = extractPreserveLinesMd(cell);
        if (fullText.isBlank()) {
            return null;
        }

        String formulation = fullText;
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
                    if (right.length() > 0) right.append("\n");
                    right.append(line);
                } else {
                    if (left.length() > 0) left.append("\n");
                    left.append(line);
                }
            }

            if (left.length() > 0 && right.length() > 0) {
                formulation = left.toString().trim();
                questions = right.toString().trim();
            }
        }

        return new ParsedRusTask(
                normalizeBlock(formulation),
                "",                                    // taskText = "" (не дублируем formulation!)
                normalizeBlock(questions),
                questionHtml
        );
    }

    // ─────────────────────────────────────────────
    //  Общий текст (блок без id) — для заданий 1-3, 20-27
    // ─────────────────────────────────────────────

    private SharedContext extractSharedContext(Element block) {
        Element c = block.clone();
        cleanServiceNodes(c);
        absolutizeImages(c);
        String html = c.html().trim();
        String text = normalizeBlock(extractPreserveLinesMd(c));
        text = removeReadTextInstruction(text);
        if (text.isBlank() && html.isBlank()) {
            return null;
        }
        return new SharedContext(text, html);
    }

    // ─────────────────────────────────────────────
    //  Тип ответа
    // ─────────────────────────────────────────────

    private FipiAnswerType detectAnswerType(Document doc, String externalId, Element block) {
        Element form = doc.getElementById("checkform" + externalId);
        if (form == null) {
            return FipiAnswerType.OPEN_ANSWER;
        }

        boolean hasVisibleInput = form.select("input[name=answer]").stream()
                .anyMatch(el -> !"hidden".equalsIgnoreCase(el.attr("type")));
        if (hasVisibleInput) {
            return FipiAnswerType.SHORT_ANSWER;
        }

        if (!form.select("select[name^=ans]").isEmpty()) {
            return FipiAnswerType.MATCHING;
        }

        if (!form.select("[onclick*=selectVariant]").isEmpty()
                || !block.select("[onclick*=selectVariant]").isEmpty()) {
            return FipiAnswerType.MULTI_CHOICE;
        }

        return FipiAnswerType.UNKNOWN;
    }

    private String extractVariants(Element block) {
        Elements variantEls = block.select("[onclick*=selectVariant]");
        if (variantEls.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        int n = 0;
        for (Element el : variantEls) {
            Element c = el.clone();
            cleanServiceNodes(c);
            String text = normalizeBlock(extractPreserveLinesMd(c));
            if (text.isBlank()) {
                continue;
            }
            n++;
            if (!sb.isEmpty()) {
                sb.append("\n");
            }
            sb.append(n).append(") ").append(text);
        }
        return sb.toString();
    }

    // ─────────────────────────────────────────────
    //  Чистка и нормализация HTML
    // ─────────────────────────────────────────────

    private void cleanServiceNodes(Element root) {
        root.select("div.hint, script, style, noscript").remove();
        root.select(".actions, .answer_block, .answer-button, .task-status, .prob_answer").remove();
        root.select("[id^=checkform]").remove();
        root.select("button, input, select, textarea, form").remove();
        for (Element el : root.select("[onclick]")) el.removeAttr("onclick");
        for (Element el : root.select("[onmouseover]")) el.removeAttr("onmouseover");
        for (Element el : root.select("[onmouseout]")) el.removeAttr("onmouseout");
    }

    private void absolutizeImages(Element root) {
        for (Element img : root.select("img")) {
            String abs = img.absUrl("src");
            if (abs.isBlank()) abs = img.attr("src");
            img.attr("src", abs);
        }
    }

    // ─────────────────────────────────────────────
    //  Извлечение текста из Element
    // ─────────────────────────────────────────────

    private String extractPreserveLines(Element el) {
        Element c = el.clone();

        c.select("p, li, div.left_margin").prepend("\\n");
        c.select("br").append("\\n");
        c.select("tr").prepend("\\n");
        // Ячейки таблиц разделяем пробелом (вместо " | ")
        c.select("td, th").append(" ");

        c.select("sup").prepend("^");
        c.select("sub").prepend("_");

        String text = c.text()
                .replace("\\n", "\n")
                .replace("Свернуть", "")
                .replace("Развернуть", "")
                .replace("Показать", "")
                .replace("Скрыть", "");

        // Дополнительная чистка труб (на случай, если остались)
        text = destroyTablePipes(text);

        return normalizeBlock(cleanText(text));
    }

    /**
     * Вычищает остатки "|" (труб) из плоского текста.
     */
    private String destroyTablePipes(String text) {
        if (text == null) {
            return "";
        }
        // Убираем pipe в конце строки
        text = text.replaceAll("(?m)\\s*\\|\\s*$", "");
        // Убираем pipe перед переносом строки
        text = text.replaceAll("\\s*\\|\\s*(?=\\R|$)", "");
        // Убираем pipe в начале строки
        text = text.replaceAll("(?m)^\\s*\\|\\s*", "");
        // Схлопываем повторяющиеся разделители
        text = text.replaceAll("(?m)(?:\\s*\\|\\s*)+", " ");
        return text;
    }

    /**
     * То же, что extractPreserveLines, но ПРЕДВАРИТЕЛЬНО оборачивает выделения
     * в markdown-маркеры: **bold**, _italic_, __underline__, ~~colored~~.
     */
    private String extractPreserveLinesMd(Element el) {
        Element c = el.clone();

        for (Element b : c.select("b, strong")) {
            b.prependText("**");
            b.appendText("**");
        }
        for (Element e : c.select("em, i")) {
            e.prependText("_");
            e.appendText("_");
        }
        for (Element u : c.select("u")) {
            u.prependText("__");
            u.appendText("__");
        }
        for (Element s : c.select("span[style]")) {
            String style = s.attr("style").toLowerCase();
            if (style.contains("color") || style.contains("background")
                    || style.contains("font-weight") || style.contains("text-decoration")) {
                s.prependText("~~");
                s.appendText("~~");
            }
        }
        for (Element f : c.select("font[color]")) {
            f.prependText("~~");
            f.appendText("~~");
        }

        return extractPreserveLines(c);
    }

    private String getHintText(Element block) {
        Element hintEl = block.selectFirst("div.hint");
        if (hintEl == null) return null;
        return cleanText(hintEl.text());
    }

    private List<String> splitMeaningfulLines(String text) {
        List<String> result = new ArrayList<>();
        if (text == null || text.isBlank()) return result;
        for (String raw : text.split("\n")) {
            String line = normalizeBlock(raw);
            if (!line.isBlank()) {
                result.add(line);
            }
        }
        return result;
    }

    /**
     * Определяет, является ли строка "телом" задания (материал для работы),
     * а не инструкцией.
     */
    private boolean looksLikeTaskBody(String line) {
        if (line == null || line.isBlank()) return false;

        String trimmed = line.trim();

        // Убираем markdown-маркеры для эвристики
        String plain = trimmed
                .replace("**", "")
                .replace("__", "")
                .replace("~~", "")
                .replace("_", "")
                .trim();

        String lower = plain.toLowerCase();

        // Это явно продолжение инструкции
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

        // Нумерация вида (1), (2), (3) — это тело задания
        if (plain.contains("(1)") || plain.contains("(2)") || plain.contains("(3)")) {
            return true;
        }

        // Пункты вида 1) ..., 2) ..., 1. ... или **1)** ...
        if (plain.matches("^\\*?\\*?\\d+[)\\.].*")) {
            return true;
        }

        boolean instructionLike =
                lower.startsWith("расставьте") || lower.startsWith("укажите")
                        || lower.startsWith("определите") || lower.startsWith("отредактируйте")
                        || lower.startsWith("выпишите") || lower.startsWith("найдите")
                        || lower.startsWith("раскройте") || lower.startsWith("вставьте")
                        || lower.startsWith("выберите");

        return !instructionLike;
    }

    // ─────────────────────────────────────────────
    //  Нормализация
    // ─────────────────────────────────────────────

    private String normalizeBlock(String s) {
        if (s == null) return "";
        String t = s.replace("\u00AD", "").replace("\u00A0", " ").replace("\u200B", "")
                .replace("\r", "").trim();
        t = t.replaceAll("[ \\t]+", " ");

        // Добиваем остатки труб в начале и конце строк
        t = t.replaceAll("(?m)^[\\s|]+", "");
        t = t.replaceAll("(?m)[\\s|]+$", "");

        t = t.replaceAll(" *\n *", "\n");
        t = t.replaceAll("\n{3,}", "\n\n");

        // ── Схлопываем дублирующиеся markdown-маркеры ──
        // **** → ** (bold)
        t = t.replaceAll("\\*{4,}", "**");
        // ____ → __ (underline)
        t = t.replaceAll("_{4,}", "__");

        // ── НОВОЕ: убираем ** вокруг номеров пунктов в списках ──
        // **1)** → 1), **2)** → 2), ... **12)** → 12)
        t = t.replaceAll("(?m)^\\*\\*(\\d+\\))\\*\\*", "$1");
        // То же самое, но не в начале строки (на случай если пункт внутри текста)
        t = t.replaceAll("\\*\\*(\\d+\\))\\*\\*", "$1");

        // **А)** → А), **Б)** → Б) — для matching-заданий
        t = t.replaceAll("(?m)^\\*\\*([А-ЯЁA-Z]\\))\\*\\*", "$1");
        t = t.replaceAll("\\*\\*([А-ЯЁA-Z]\\))\\*\\*", "$1");

        return t.trim();
    }

    private String cleanText(String text) {
        if (text == null) return "";
        return text.replace("\u00AD", "").replace("\u00A0", " ").replace("\u200B", "").trim();
    }

    private String removeReadTextInstruction(String text) {
        if (text == null) return "";
        return text.replaceAll("(?i)Прочитайте\\s+текст\\s+и\\s+выполните\\s+задания\\.?\\s*", "")
                .trim();
    }

    /**
     * Fallback: собирает простейший HTML из плоского текста,
     * если questionHtml оказался пустым.
     */
    private String simpleHtmlFromPlain(String plain) {
        if (plain == null || plain.isBlank()) {
            return "";
        }

        String escaped = plain
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;");

        // Markdown-маркеры → HTML-теги
        escaped = escaped.replaceAll("\\*\\*(.+?)\\*\\*", "<b>$1</b>");
        escaped = escaped.replaceAll("__(.+?)__", "<u>$1</u>");
        escaped = escaped.replaceAll("~~(.+?)~~", "<span style=\"background:yellow\">$1</span>");
        escaped = escaped.replaceAll("(?<!\\w)_(.+?)_(?!\\w)", "<i>$1</i>");

        escaped = escaped.replace("\n", "<br>\n");

        return "<div>" + escaped + "</div>";
    }

    private void sleep(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }

    // ─────────────────────────────────────────────
    //  DTO-шки
    // ─────────────────────────────────────────────

    private record ParsedRusTask(
            String formulation,
            String taskText,
            String questions,
            String questionHtml
    ) {}

    private record SharedContext(String text, String html) {}
}