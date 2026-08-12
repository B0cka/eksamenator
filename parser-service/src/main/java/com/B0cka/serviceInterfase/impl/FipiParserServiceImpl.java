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
 *     - taskText — плоский текст общего контекста (для заданий 1-3, 20-27) или
 *       сам текст задания, тоже с markdown-маркерами.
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
 *
 * КЛЮЧЕВОЕ ИСПРАВЛЕНИЕ относительно предыдущей версии:
 *  - cleanServiceNodes стал МИНИМАЛЬНЫМ — удаляет только служебные теги
 *    (script, style, hint, form, button, input, checkform*).
 *  - .left_margin и .minor БОЛЬШЕ НЕ УДАЛЯЮТСЯ — в них лежит контент заданий
 *    (именно там часто бывает выделенное слово!). Раньше их удаление
 *    молча убивало выделения.
 *  - [id^=i] больше не удаляется как класс — это была ошибка, под которую
 *    попадали контентные элементы с id вроде "intro", "info" и т.п.
 *    Теперь точечно удаляется только [id^=checkform].
 *  - questionHtml теперь гарантируется для ВСЕХ типов: shared-context,
 *    distractors-table, matching, inner-table, plain text.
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

        // FIPI иногда лениво рендерит пагинацию — ждём до 5 сек, что кнопка появится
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
        // НЕ сбрасывается между пронумерованными заданиями — несколько заданий
        // могут ссылаться на один и тот же текст. Сбрасывается только когда
        // встречаем НОВЫЙ shared-блок (т.е. новый общий текст).
        String pendingSharedText = null;          // plain (с markdown-маркерами) — для taskText
        String pendingSharedQuestionHtml = null;  // HTML с выделениями — для questionHtml

        for (Element block : blocks) {
            String rawId = block.id();

            // ── Блок без id — общий текст (например, "Прочитайте текст…") ──
            // Это блок, на который ссылаются задания 1-3, 20-27.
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
                    // Пронумерованное задание (1-3, 20-27) после shared-блока:
                    //   taskText     = ТОЛЬКО общий текст (как было в старой логике,
                    //                  формулировка самого задания уже в formulation)
                    //   questionHtml = общий HTML + HTML задания (фронт рендерит
                    //                  общий текст с выделениями, потом само задание)
                    finalTaskText = pendingSharedText;
                    if (pendingSharedQuestionHtml != null && !pendingSharedQuestionHtml.isBlank()) {
                        finalQuestionHtml = pendingSharedQuestionHtml + "\n" + parsed.questionHtml;
                    }
                    // НЕ сбрасываем pendingShared* — следующие задания того же текста
                    log.info("FIPI-RUS: задание с номером '{}', прикрепляем общий текст", hintText);

                } else if (pendingSharedText != null) {
                    // Старая логика для непронумерованных заданий: префиксуем общий текст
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

    /**
     * Главный разбор qblock'а. Возвращает ParsedRusTask со всеми полями.
     *
     * ВАЖНО: questionHtml — это очищенный HTML ВСЕГО блока (включая варианты
     * ответов, matching-таблицы и т.д.), а не только cell_0. Так в HTML попадают
     * distractors-table, которые физически лежат в td.cell_1. Выделения
     * (b, strong, em, i, u, span.style, font) сохранены.
     *
     * Плоский текст (formulation) берётся из cell_0 с markdown-маркерами
     * выделений: **bold**, _italic_, __underline__.
     */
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

        // ── 1. Distractors-table: ищем по ВСЕМУ блоку, не только в cell_0 ──
        //    (distractors-table физически лежит в td.cell_1)
        ParsedRusTask withDistractors = parseWithDistractorsTable(block, cell, questionHtml);
        if (withDistractors != null) {
            return withDistractors;
        }

        // ── 2. Matching-таблица с двумя колонками (типы 8, 22) — ищем в cell_0 ──
        ParsedRusTask withMatching = parseWithMatchingColumns(cell, questionHtml);
        if (withMatching != null) {
            return withMatching;
        }

        // ── 3. Inner-table обычного вида — ищем в cell_0 ──
        ParsedRusTask withInner = parseWithInnerQuestionTable(cell, questionHtml);
        if (withInner != null) {
            return withInner;
        }

        // ── 4. Обычный текст (в т.ч. задания 1-3, 20-27 после shared-блока) ──
        return parsePlainText(cell, questionHtml);
    }

    /**
     * Distractors-table: варианты ответов в отдельных строках.
     * ВАЖНО: ищем по всему блоку, потому что distractors-table лежит в td.cell_1,
     * а не в td.cell_0. Возвращаем ПОЛНЫЙ HTML блока как questionHtml.
     */
    private ParsedRusTask parseWithDistractorsTable(Element block, Element cell, String questionHtml) {
        Element distractorsTable = block.selectFirst("table.distractors-table");
        if (distractorsTable == null) {
            return null;
        }

        // formulation = текст cell_0 (вопрос) с markdown-маркерами выделений
        Element cellForFormulation = cell.clone();
        cellForFormulation.select("table.distractors-table").remove();
        cleanServiceNodes(cellForFormulation);
        absolutizeImages(cellForFormulation);
        String formulation = normalizeBlock(extractPreserveLinesMd(cellForFormulation));

        // questions = содержимое distractors-table с markdown-маркерами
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

        // Если distractors пуст (что странно), попробуем варианты через selectVariant,
        // как в math-парсере — это запасной путь на случай другой разметки.
        if (questions.length() == 0) {
            String altVariants = extractVariants(block);
            if (!altVariants.isBlank()) {
                questions.append(altVariants);
            }
        }

        return new ParsedRusTask(
                formulation,
                formulation,                       // taskText = формулировка (без shared)
                normalizeBlock(questions.toString()),
                questionHtml                       // полный HTML блока, включая distractors-table
        );
    }

    /** Matching-таблица: слева блок А/Б/В, справа 1/2/3 */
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

        // matching-таблица: есть характерные заголовки
        boolean isMatching =
                right.toUpperCase().contains("ГРАММАТИЧЕСКИЕ") ||
                        right.toUpperCase().contains("ПРЕДЛОЖЕНИЯ") ||
                        left.toUpperCase().contains("ПРЕДЛОЖЕНИЯ");
        if (!isMatching) {
            return null;
        }

        // HTML: обрезаем inner-tables, оставляя всё остальное (включая форматирование)
        Element cellForFormulation = cell.clone();
        cellForFormulation.select("table[cellpadding='3']").remove();
        cleanServiceNodes(cellForFormulation);
        absolutizeImages(cellForFormulation);
        String formulation = normalizeBlock(extractPreserveLinesMd(cellForFormulation));

        // Matching: taskText = левая колонка (А/Б/В), questions = правая (1/2/3).
        // Полное соответствие пар видно в questionHtml (там обе таблицы).
        return new ParsedRusTask(
                formulation,
                left,
                right,
                questionHtml                       // полный HTML блока, включая matching-таблицы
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

        // matching-таблицу здесь не обрабатываем (для неё есть отдельный метод)
        boolean isMatchingTable =
                rawInner.toUpperCase().contains("ГРАММАТИЧЕСКИЕ") &&
                        rawInner.toUpperCase().contains("ПРЕДЛОЖЕНИЯ");
        if (isMatchingTable) {
            return null;
        }

        // formulation = текст до inner-table с markdown-маркерами
        Element cellForFormulation = cell.clone();
        cellForFormulation.select("table[cellpadding='3']").remove();
        cleanServiceNodes(cellForFormulation);
        absolutizeImages(cellForFormulation);
        String formulation = normalizeBlock(extractPreserveLinesMd(cellForFormulation));

        return new ParsedRusTask(
                formulation,
                "",
                rawInner,
                questionHtml                       // полный HTML блока, включая inner table
        );
    }

    /** Обычный текст без таблиц (задания 1-3, 20-27, открытые ответы) */
    private ParsedRusTask parsePlainText(Element cell, String questionHtml) {
        String fullText = extractPreserveLinesMd(cell);
        if (fullText.isBlank()) {
            return null;
        }

        String formulation = fullText;
        String questions = "";
        String taskText = fullText;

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
                normalizeBlock(taskText),
                normalizeBlock(questions),
                questionHtml
        );
    }

    // ─────────────────────────────────────────────
    //  Общий текст (блок без id) — для заданий 1-3, 20-27
    // ─────────────────────────────────────────────

    /**
     * Извлекает общий контекст из блока без id.
     * Возвращает и plain (с markdown-маркерами), и HTML (с сохранением тегов).
     * В HTML ВАЖНО сохранить .left_margin — там лежит текст с выделениями!
     */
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
    //  Тип ответа — по образцу math-парсера
    // ─────────────────────────────────────────────

    /**
     * Определяет тип ответа по структуре формы checkform{externalId}.
     * Логика идентична FipiMathParserServiceImpl.detectAnswerType —
     * это нужно фронту, чтобы решить, какой виджет ответа рисовать.
     */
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

    /**
     * Запасной путь извлечения вариантов: для заданий, где варианты кликаются
     * через selectVariant{externalId}(N) — типично для части с multiple choice.
     * Возвращает пронумерованный список, как в math-парсере.
     */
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

    /**
     * Удаляет СЛУЖЕБНЫЕ теги, КОТОРЫЕ НЕ ДОЛЖНЫ ПОПАСТЬ В ВЫВОД.
     *
     * ВАЖНО (это главный фикс):
     *  - НЕ удаляем b/strong/em/i/u — это и есть то, ради чего всё затевалось.
     *  - НЕ удаляем .left_margin и .minor — в них лежит контент заданий
     *    (в т.ч. выделенные слова для заданий типа 3). Раньше их удаление
     *    молча убивало выделения.
     *  - НЕ удаляем [id^=i] как класс — это была ошибка, под которую попадали
     *    контентные элементы. Точечно удаляем только [id^=checkform].
     *  - НЕ удаляем span/font — в них часто лежит color/font-weight для выделений.
     *
     * Удаляем только:
     *  - div.hint (служебная КЭС-мета ФИПИ),
     *  - script/style/noscript (мусор),
     *  - .actions/.answer_block/.answer-button/.task-status/.prob_answer
     *    (кнопки и статус проверки — не нужны в контенте),
     *  - [id^=checkform] (форма ответа),
     *  - button/input/select/textarea/form (элементы ввода),
     *  - onclick/onmouseover/onmouseout (инлайн-скрипты).
     */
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

    /**
     * Извлекает плоский текст, СОХРАНЯЯ СТРУКТУРУ СТРОК (p, br, tr, li,
     * div.left_margin) и заменяя sup/sub на ^ и _.
     * Под sup/sub: для маркеров степени/индекса.
     *
     * ВНИМАНИЕ: текст берётся через Element.text() — он выкидывает все теги,
     * поэтому ВЫДЕЛЕНИЯ (b/strong/em/i/u) ТЕРЯЮТСЯ. Если нужно сохранить
     * выделения в плоском тексте, используй extractPreserveLinesMd (ниже).
     */
    private String extractPreserveLines(Element el) {
        Element c = el.clone();

        c.select("p, li, div.left_margin").prepend("\\n");
        c.select("br").append("\\n");
        c.select("tr").prepend("\\n");
        c.select("td, th").append(" ");

        c.select("sup").prepend("^");
        c.select("sub").prepend("_");

        String text = c.text()
                .replace("\\n", "\n")
                .replace("Свернуть", "")
                .replace("Развернуть", "")
                .replace("Показать", "")
                .replace("Скрыть", "");

        // Убираем палки в начале строк
        text = text.replaceAll("(?m)^\\s*\\|\\s*", "");

        return normalizeBlock(cleanText(text));
    }

    /**
     * То же, что extractPreserveLines, но ПРЕДВАРИТЕЛЬНО оборачивает выделения
     * в markdown-маркеры, чтобы они выжили после .text():
     *   <b>/<strong>        → **bold**
     *   <em>/<i>             → _italic_
     *   <u>                  → __underline__
     *   <span style="color: red">…</span> → ~~colored~~ (маркер, что слово выделено)
     *
     * Зачем: фронт в первую очередь рендерит questionHtml (там выделения живые),
     * но formulation/taskText/questions тоже нужны — например, для поиска или
     * для ИИ-проверки. markdown-маркеры позволяют "увидеть" выделение без HTML.
     */
    private String extractPreserveLinesMd(Element el) {
        Element c = el.clone();

        // b/strong → **bold**
        for (Element b : c.select("b, strong")) {
            b.prependText("**");
            b.appendText("**");
        }
        // em/i → _italic_
        for (Element e : c.select("em, i")) {
            e.prependText("_");
            e.appendText("_");
        }
        // u → __underline__
        for (Element u : c.select("u")) {
            u.prependText("__");
            u.appendText("__");
        }
        // span с color/background — маркер ~~выделено~~, чтобы ИИ/поиск видел
        // (точный цвет в плоском тексте не передать, но сам факт выделения важен)
        for (Element s : c.select("span[style]")) {
            String style = s.attr("style").toLowerCase();
            if (style.contains("color") || style.contains("background")
                    || style.contains("font-weight") || style.contains("text-decoration")) {
                s.prependText("~~");
                s.appendText("~~");
            }
        }
        // font с color — то же самое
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
        t = t.replaceAll(" *\n *", "\n");
        t = t.replaceAll("\n{3,}", "\n\n");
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
