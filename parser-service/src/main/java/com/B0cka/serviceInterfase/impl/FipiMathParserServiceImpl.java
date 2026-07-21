package com.B0cka.serviceInterfase.impl;

import com.B0cka.dto.FipiAnswerType;
import com.B0cka.dto.FipiImageKind;
import com.B0cka.dto.FipiLoadRequestDto;
import com.B0cka.dto.FipiMathTaskDto;
import com.B0cka.dto.FipiTaskImageDto;
import com.B0cka.serviceInterfase.FipiImageStorage;
import com.B0cka.serviceInterfase.FipiMathParserService;
import io.github.bonigarcia.wdm.WebDriverManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.TextNode;
import org.jsoup.select.Elements;
import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Парсер заданий по МАТЕМАТИКЕ из открытого банка ФИПИ (ЕГЭ).
 *
 * Каркас (Selenium + iframe questions_container + пагинация li.button[p=N])
 * тот же, что в FipiParserServiceImpl для русского языка — движок банка
 * один для всех предметов, меняется только proj в URL.
 *
 * Ключевые отличия от русского парсера:
 *  1. Формулы в математике — это картинки. getText() их молча выбрасывает,
 *     поэтому здесь со страницы снимается innerHTML целиком (один JS-вызов
 *     на страницу вместо сотен обращений к WebElement) и разбирается Jsoup'ом.
 *  2. Все src картинок приводятся к абсолютным URL, в плоском тексте на их
 *     месте остаются маркеры [РИС N].
 *  3. Картинки ЗЕРКАЛИРУЮТСЯ: скачиваются fetch'ем через живую браузерную
 *     сессию (прямые ссылки на ege.fipi.ru с чужого фронта не работают —
 *     DDoS-Guard) и складываются в FipiImageStorage; в contentHtml и в
 *     images[].url подставляются локальные копии.
 *  4. По реальным пиксельным размерам картинки делятся на FORMULA (строчная
 *     формула) и FIGURE (чертёж/график/клетки — обязателен к показу).
 *  5. sup/sub переводятся в ^ и _ (иначе "x²" превращается в "x2").
 *  6. Тип ответа определяется по форме checkform{externalId} — той же,
 *     через которую FipiAnswerCheckServiceImpl отправляет ответы.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class FipiMathParserServiceImpl implements FipiMathParserService {

    /** Открытый банк заданий ЕГЭ, математика */
    private static final String DEFAULT_MATH_URL =
            "https://ege.fipi.ru/bank/index.php?proj=AC437B34557F88EA4115D2F374B0A07B";

    /** База для превращения относительных src картинок в абсолютные */
    private static final String FIPI_BASE_URL = "https://ege.fipi.ru/bank/";

    /** Коды КЭС вида 2.1 / 2.1.3 внутри текста подсказки */
    private static final Pattern KES_CODE_PATTERN = Pattern.compile("\\b\\d+(?:\\.\\d+)+\\b");

    private static final int DEFAULT_MAX_PAGES = 3;
    private static final long RENDER_SETTLE_MS = 500;

    /**
     * Пороги "чертёж vs формула" по реальным размерам в px.
     * Строчные формулы низкие (даже дробь редко выше ~55px), чертежи и
     * графики — от ~100px и выше. Эвристика, уточнить после живого прогона.
     */
    private static final int FIGURE_MIN_HEIGHT = 60;
    private static final int FIGURE_MIN_WIDTH = 350;

    private final FipiImageStorage imageStorage;

    @Value("${HEADLESS:true}")
    boolean headless;

    /** Скачивать ли картинки к себе (false — оставить прямые ссылки на ФИПИ) */
    @Value("${fipi.images.mirror:true}")
    boolean mirrorImages;

    @Override
    public List<FipiMathTaskDto> loadTasks(FipiLoadRequestDto request) {
        // LinkedHashMap — дедупликация по externalId с сохранением порядка
        Map<String, FipiMathTaskDto> result = new LinkedHashMap<>();
        // кэш зеркалирования на весь прогон: sourceUrl -> публичный URL копии
        Map<String, String> mirrorCache = new HashMap<>();

        String targetUrl = (request.getProjectUrl() == null || request.getProjectUrl().isBlank())
                ? DEFAULT_MATH_URL
                : request.getProjectUrl();

        int maxPages = (request.getMaxPages() == null || request.getMaxPages() <= 0)
                ? DEFAULT_MAX_PAGES
                : request.getMaxPages();

        int startPage = (request.getStartPage() == null || request.getStartPage() < 1)
                ? 1
                : request.getStartPage();

        WebDriverManager.chromedriver().setup();

        ChromeOptions options = new ChromeOptions();
        options.addArguments("--disable-blink-features=AutomationControlled");
        if (headless) {
            options.addArguments("--headless=new");
            options.addArguments("--disable-gpu");
            options.addArguments("--no-sandbox");
        } else {
            options.addArguments("--start-maximized");
        }

        WebDriver driver = new ChromeDriver(options);
        driver.manage().timeouts().scriptTimeout(Duration.ofSeconds(30));
        WebDriverWait wait = new WebDriverWait(driver, Duration.ofSeconds(20));

        try {
            driver.get(targetUrl);
            wait.until(ExpectedConditions.presenceOfElementLocated(By.id("questions_container")));

            // ── Перемотка до startPage (русский парсер это поле игнорировал) ──
            int currentPage = 1;
            while (currentPage < startPage) {
                if (!goToPage(driver, currentPage + 1)) {
                    log.warn("FIPI-MATH: не удалось домотать до страницы {}, остановились на {}",
                            startPage, currentPage);
                    return new ArrayList<>(result.values());
                }
                currentPage++;
            }

            // ── Основной цикл по страницам ──
            int parsedPages = 0;
            while (parsedPages < maxPages) {
                log.info("FIPI-MATH: страница {}", currentPage);
                long startTime = System.currentTimeMillis();

                String pageHtml = grabQuestionsHtml(driver, wait);
                if (pageHtml == null) {
                    log.error("FIPI-MATH: не удалось снять HTML страницы {}, стоп", currentPage);
                    break;
                }

                // реальные размеры картинок — пока страница ещё открыта
                Map<String, long[]> imageDims = readImageDimensions(driver);

                List<FipiMathTaskDto> pageTasks = parsePageHtml(pageHtml, imageDims, request);

                // скачиваем картинки через живую сессию, пока мы на этой странице
                if (mirrorImages) {
                    mirrorPageImages(driver, pageTasks, mirrorCache);
                }

                for (FipiMathTaskDto task : pageTasks) {
                    result.putIfAbsent(task.getExternalId(), task);
                }

                long duration = (System.currentTimeMillis() - startTime) / 1000;
                log.info("FIPI-MATH: страница {} — {} заданий за {} сек.",
                        currentPage, pageTasks.size(), duration);

                parsedPages++;
                if (parsedPages >= maxPages) {
                    log.info("FIPI-MATH: достигнут лимит страниц {}", maxPages);
                    break;
                }

                if (!goToPage(driver, currentPage + 1)) {
                    log.info("FIPI-MATH: кнопка страницы {} не найдена, парсинг завершён", currentPage + 1);
                    break;
                }
                currentPage++;
            }

        } catch (Exception e) {
            log.error("FIPI-MATH: ошибка в процессе парсинга", e);
        } finally {
            try {
                driver.quit();
            } catch (Exception ignored) {
            }
        }

        log.info("FIPI-MATH: всего задач собрано {}", result.size());
        return new ArrayList<>(result.values());
    }

    // ─────────────────────────────────────────────
    //  Selenium: съём HTML и пагинация
    // ─────────────────────────────────────────────

    /**
     * Ждёт появления заданий, дожидается дозагрузки картинок и снимает
     * innerHTML контейнера одним JS-вызовом. Работает и когда задания
     * в iframe questions_container, и когда прямо в корне.
     */
    private String grabQuestionsHtml(WebDriver driver, WebDriverWait wait) {
        try {
            wait.until(d -> readFirstQblockId(d) != null);
        } catch (TimeoutException e) {
            log.error("FIPI-MATH: блоки .qblock так и не появились");
            return null;
        }
        sleep(RENDER_SETTLE_MS);

        // ждём, пока догрузятся картинки: без этого naturalWidth даст нули,
        // а классификация формула/чертёж развалится
        try {
            new WebDriverWait(driver, Duration.ofSeconds(10)).until(d ->
                    Boolean.TRUE.equals(((JavascriptExecutor) d).executeScript(
                            "var fr = document.getElementById('questions_container');" +
                                    "var doc = (fr && fr.contentDocument) ? fr.contentDocument : document;" +
                                    "return Array.prototype.every.call(doc.images, function(i){ return i.complete; });"
                    )));
        } catch (TimeoutException e) {
            log.warn("FIPI-MATH: не все картинки догрузились за 10 сек, размеры могут быть неполными");
        }

        return (String) ((JavascriptExecutor) driver).executeScript(
                "var fr = document.getElementById('questions_container');" +
                        "var doc = (fr && fr.contentDocument) ? fr.contentDocument : document;" +
                        "return doc.body ? doc.body.innerHTML : null;"
        );
    }

    /**
     * Реальные размеры всех картинок страницы: абсолютный src -> [width, height].
     * Браузер в i.src всегда отдаёт абсолютный URL — он совпадает с тем,
     * что Jsoup строит через absUrl() от той же базы.
     */
    @SuppressWarnings("unchecked")
    private Map<String, long[]> readImageDimensions(WebDriver driver) {
        Map<String, long[]> dims = new HashMap<>();
        try {
            Object res = ((JavascriptExecutor) driver).executeScript(
                    "var fr = document.getElementById('questions_container');" +
                            "var doc = (fr && fr.contentDocument) ? fr.contentDocument : document;" +
                            "return Array.prototype.map.call(doc.images, function(i){" +
                            "  return [i.src, i.naturalWidth, i.naturalHeight];" +
                            "});"
            );
            if (res instanceof List<?> rows) {
                for (Object row : rows) {
                    if (row instanceof List<?> t && t.size() == 3) {
                        String src = String.valueOf(t.get(0));
                        long w = ((Number) t.get(1)).longValue();
                        long h = ((Number) t.get(2)).longValue();
                        dims.put(src, new long[]{w, h});
                    }
                }
            }
        } catch (Exception e) {
            log.warn("FIPI-MATH: не удалось прочитать размеры картинок: {}", e.getMessage());
        }
        return dims;
    }

    /**
     * id первого блока задания (q{GUID}) — маркер того, какая страница сейчас загружена.
     * Читаем через contentDocument, без хождений switchTo() туда-обратно.
     */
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

    /**
     * Клик по кнопке пагинации (li.button[p=N], живёт вне iframe)
     * и ожидание фактической смены контента вместо слепого sleep(2000).
     */
    private boolean goToPage(WebDriver driver, int pageNum) {
        driver.switchTo().defaultContent();

        List<WebElement> buttons = driver.findElements(
                By.xpath("//li[contains(@class, 'button') and @p='" + pageNum + "']"));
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
            log.warn("FIPI-MATH: контент не сменился за 10 сек после клика на страницу {}", pageNum);
        }
        return true;
    }

    // ─────────────────────────────────────────────
    //  Зеркалирование картинок
    // ─────────────────────────────────────────────

    /**
     * Скачивает картинки всех заданий страницы через fetch в браузерной сессии —
     * это единственный канал, который гарантированно проходит DDoS-Guard
     * (те же куки, тот же TLS, тот же IP; к тому же картинки уже в кэше браузера).
     * Складывает в FipiImageStorage и подменяет url + src в contentHtml.
     */
    private void mirrorPageImages(WebDriver driver, List<FipiMathTaskDto> tasks,
                                  Map<String, String> mirrorCache) {
        int ok = 0;
        int failed = 0;

        for (FipiMathTaskDto task : tasks) {
            if (task.getImages() == null || task.getImages().isEmpty()) {
                continue;
            }
            boolean anyMirrored = false;

            for (FipiTaskImageDto image : task.getImages()) {
                String sourceUrl = image.getSourceUrl();
                if (sourceUrl == null || sourceUrl.isBlank()) {
                    continue;
                }

                String stored = mirrorCache.get(sourceUrl);
                if (stored == null) {
                    stored = downloadAndStore(driver, sourceUrl);
                    if (stored != null) {
                        mirrorCache.put(sourceUrl, stored);
                    }
                }

                if (stored != null) {
                    image.setUrl(stored);
                    image.setMirrored(true);
                    anyMirrored = true;
                    ok++;
                } else {
                    failed++;
                    if (image.getKind() == FipiImageKind.FIGURE) {
                        // без чертежа задание неполноценно — отдельный крик в лог
                        log.error("FIPI-MATH: задание {} — ЧЕРТЁЖ не скачался ({}), " +
                                "задание без него нечитабельно", task.getExternalId(), sourceUrl);
                    }
                }
            }

            if (anyMirrored) {
                rewriteContentHtml(task);
            }
        }

        if (ok + failed > 0) {
            log.info("FIPI-MATH: зеркалирование картинок — ок {}, не удалось {}", ok, failed);
        }
    }

    /** @return публичный URL сохранённой копии либо null при неудаче */
    private String downloadAndStore(WebDriver driver, String sourceUrl) {
        String dataUrl = fetchAsDataUrl(driver, sourceUrl);
        if (dataUrl == null) {
            // одна повторная попытка — DDoS-Guard иногда отбивает первый запрос
            sleep(300);
            dataUrl = fetchAsDataUrl(driver, sourceUrl);
        }
        if (dataUrl == null) {
            return null;
        }

        try {
            int comma = dataUrl.indexOf(',');
            String meta = dataUrl.substring("data:".length(), comma); // например image/png;base64
            String contentType = meta.split(";")[0];
            byte[] bytes = Base64.getDecoder().decode(dataUrl.substring(comma + 1));

            if (bytes.length == 0) {
                log.warn("FIPI-MATH: пустой ответ при скачивании {}", sourceUrl);
                return null;
            }

            String fileName = buildFileName(sourceUrl, contentType);
            return imageStorage.store(fileName, bytes, contentType);

        } catch (Exception e) {
            log.warn("FIPI-MATH: не удалось сохранить картинку {}: {}", sourceUrl, e.getMessage());
            return null;
        }
    }

    /**
     * fetch картинки в контексте страницы -> data:URL (base64).
     * Выполняется в top-документе: он на том же origin (ege.fipi.ru),
     * что и картинки, так что CORS не мешает.
     */
    private String fetchAsDataUrl(WebDriver driver, String url) {
        try {
            Object res = ((JavascriptExecutor) driver).executeAsyncScript(
                    "var url = arguments[0];" +
                            "var done = arguments[arguments.length - 1];" +
                            "fetch(url, {credentials: 'include'})" +
                            "  .then(function(r){ if (!r.ok) throw new Error('HTTP ' + r.status); return r.blob(); })" +
                            "  .then(function(b){" +
                            "    var fr = new FileReader();" +
                            "    fr.onloadend = function(){ done(fr.result); };" +
                            "    fr.onerror = function(){ done('ERR:FileReader'); };" +
                            "    fr.readAsDataURL(b);" +
                            "  })" +
                            "  .catch(function(e){ done('ERR:' + e.message); });",
                    url
            );
            String s = res == null ? null : res.toString();
            if (s == null || !s.startsWith("data:")) {
                log.warn("FIPI-MATH: fetch {} -> {}", url, s);
                return null;
            }
            return s;
        } catch (Exception e) {
            log.warn("FIPI-MATH: fetch {} упал: {}", url, e.getMessage());
            return null;
        }
    }

    /**
     * Детерминированное имя файла от хэша исходного URL: повторный парсинг
     * перезаписывает те же файлы, дублей и мусора не копится.
     */
    private String buildFileName(String sourceUrl, String contentType) {
        String hash;
        try {
            byte[] digest = MessageDigest.getInstance("SHA-1")
                    .digest(sourceUrl.getBytes(StandardCharsets.UTF_8));
            hash = HexFormat.of().formatHex(digest, 0, 10);
        } catch (Exception e) {
            hash = Integer.toHexString(sourceUrl.hashCode());
        }

        String ext = switch (contentType == null ? "" : contentType.toLowerCase()) {
            case "image/png" -> "png";
            case "image/gif" -> "gif";
            case "image/jpeg", "image/jpg" -> "jpg";
            case "image/svg+xml" -> "svg";
            case "image/webp" -> "webp";
            case "image/bmp" -> "bmp";
            default -> extFromUrl(sourceUrl);
        };
        return "fipi_" + hash + "." + ext;
    }

    private String extFromUrl(String url) {
        Matcher m = Pattern.compile("\\.(png|gif|jpe?g|svg|webp|bmp)(?:[?#]|$)",
                Pattern.CASE_INSENSITIVE).matcher(url);
        return m.find() ? m.group(1).toLowerCase() : "bin";
    }

    /** Подменяет src картинок в contentHtml на рабочие (локальные) URL по порядку следования */
    private void rewriteContentHtml(FipiMathTaskDto task) {
        if (task.getContentHtml() == null || task.getImages() == null || task.getImages().isEmpty()) {
            return;
        }
        Document doc = Jsoup.parseBodyFragment(task.getContentHtml(), FIPI_BASE_URL);
        Elements imgs = doc.body().select("img");
        List<FipiTaskImageDto> images = task.getImages();

        for (int i = 0; i < imgs.size() && i < images.size(); i++) {
            String workUrl = images.get(i).getUrl();
            if (workUrl != null && !workUrl.isBlank()) {
                imgs.get(i).attr("src", workUrl);
            }
        }
        task.setContentHtml(doc.body().html());
    }

    // ─────────────────────────────────────────────
    //  Jsoup: разбор снятого HTML (офлайн, без браузера)
    // ─────────────────────────────────────────────

    private List<FipiMathTaskDto> parsePageHtml(String html, Map<String, long[]> imageDims,
                                                FipiLoadRequestDto request) {
        List<FipiMathTaskDto> tasks = new ArrayList<>();

        // baseUri нужен, чтобы absUrl() правильно разворачивал относительные src
        Document doc = Jsoup.parse(html, FIPI_BASE_URL);
        Elements blocks = doc.select("div.qblock");
        log.info("FIPI-MATH: найдено блоков: {}", blocks.size());

        for (Element block : blocks) {
            String rawId = block.id();

            // В математике общих текстовых блоков (безымянных qblock) быть не должно,
            // но на всякий случай просто пропускаем их, а не падаем
            if (rawId == null || !rawId.startsWith("q") || rawId.length() < 2) {
                log.debug("FIPI-MATH: пропущен блок без id задания");
                continue;
            }
            String externalId = rawId.substring(1);

            try {
                FipiMathTaskDto dto = parseTaskBlock(doc, block, externalId, imageDims, request);
                if (dto != null) {
                    tasks.add(dto);
                }
            } catch (Exception e) {
                log.error("FIPI-MATH: ошибка разбора блока {}: {}", externalId, e.getMessage(), e);
            }
        }
        return tasks;
    }

    private FipiMathTaskDto parseTaskBlock(Document doc, Element block, String externalId,
                                           Map<String, long[]> imageDims,
                                           FipiLoadRequestDto request) {
        Element cell = block.selectFirst("td.cell_0");
        if (cell == null) {
            cell = block; // fallback: разбираем блок целиком
        }

        // ── Подсказка банка (КЭС и пр.) ──
        String hint = "";
        Element hintEl = block.selectFirst("div.hint");
        if (hintEl != null) {
            hint = cleanText(hintEl.text());
        }
        String kes = extractKesCodes(hint);

        // ── HTML-версия: чистим служебное, absolutize картинки, метаданные ──
        Element htmlClone = cell.clone();
        htmlClone.select("div.hint, script, style, noscript").remove();

        List<FipiTaskImageDto> images = new ArrayList<>();
        for (Element img : htmlClone.select("img")) {
            String abs = img.absUrl("src");
            if (abs.isBlank()) {
                abs = img.attr("src");
            }
            img.attr("src", abs);

            long[] wh = imageDims.get(abs);
            int w = wh == null ? 0 : (int) wh[0];
            int h = wh == null ? 0 : (int) wh[1];

            images.add(FipiTaskImageDto.builder()
                    .url(abs)          // до зеркалирования рабочий URL = исходный
                    .sourceUrl(abs)
                    .width(w)
                    .height(h)
                    .kind(classifyImage(w, h))
                    .mirrored(false)
                    .build());
        }
        String contentHtml = htmlClone.html();

        // ── Текстовая версия: картинки -> маркеры [РИС N] ──
        Element textClone = htmlClone.clone();
        int imgNum = 0;
        for (Element img : textClone.select("img")) {
            imgNum++;
            img.replaceWith(new TextNode(" [РИС " + imgNum + "] "));
        }
        String formulation = extractTextPreserveLines(textClone);

        if (formulation.isBlank() && images.isEmpty()) {
            log.warn("FIPI-MATH: пустой блок {}, пропущен", externalId);
            return null;
        }

        // ── Варианты ответа (редкий для математики случай MULTI_CHOICE) ──
        // Внимание: варианты остаются и в formulation/contentHtml,
        // options — их отдельная копия для удобства фронта
        String options = extractVariants(block);

        // ── Тип ответа по форме проверки ──
        FipiAnswerType answerType = detectAnswerType(doc, externalId, block);

        return FipiMathTaskDto.builder()
                .grade(request.getGrade())
                .subject(request.getSubject())
                .externalId(externalId)
                .formulation(formulation)
                .contentHtml(contentHtml)
                .images(images)
                .options(options)
                .answerType(answerType)
                .hint(hint)
                .kes(kes)
                .taskType("FIPI_MATH")
                .source("FIPI")
                .build();
    }

    /**
     * FORMULA vs FIGURE по реальным размерам. Нулевые размеры (картинка
     * не догрузилась или размер не сняли) -> UNKNOWN: фронту безопаснее
     * показать такую картинку блоком, как FIGURE.
     */
    private FipiImageKind classifyImage(int width, int height) {
        if (width <= 0 || height <= 0) {
            return FipiImageKind.UNKNOWN;
        }
        if (height >= FIGURE_MIN_HEIGHT || width >= FIGURE_MIN_WIDTH) {
            return FipiImageKind.FIGURE;
        }
        return FipiImageKind.FORMULA;
    }

    /**
     * Классификация по форме checkform{externalId} — зеркально логике
     * FipiAnswerCheckServiceImpl (шаг "Определяем тип задания").
     * Формы нет вообще -> задание части 2 с развёрнутым ответом.
     */
    private FipiAnswerType detectAnswerType(Document doc, String externalId, Element block) {
        // getElementById, а не селектор #...: GUID может начинаться с цифры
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
            String text = normalizeBlock(cleanText(el.text()));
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
    //  Извлечение текста
    // ─────────────────────────────────────────────

    /**
     * Плоский текст с сохранением строк (идиома из русского парсера) плюс
     * математические поправки: sup/sub -> ^/_ и построчные таблицы.
     */
    private String extractTextPreserveLines(Element el) {
        Element c = el.clone();

        c.select("p, li, div.left_margin").prepend("\\n");
        c.select("br").append("\\n");
        c.select("tr").prepend("\\n");
        c.select("td, th").append(" | ");

        // степени и индексы: x<sup>2</sup> -> x^2, a<sub>1</sub> -> a_1
        c.select("sup").prepend("^");
        c.select("sub").prepend("_");

        String text = c.text()
                .replace("\\n", "\n")
                // служебные надписи интерфейса банка
                .replace("Свернуть", "")
                .replace("Развернуть", "")
                .replace("Показать", "")
                .replace("Скрыть", "");

        // убираем висячие разделители ячеек в концах строк
        text = text.replaceAll("\\s*\\|\\s*(?=\n|$)", "");

        return normalizeBlock(cleanText(text));
    }

    private String extractKesCodes(String hint) {
        if (hint == null || hint.isBlank()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        Matcher m = KES_CODE_PATTERN.matcher(hint);
        while (m.find()) {
            if (!sb.isEmpty()) {
                sb.append(", ");
            }
            sb.append(m.group());
        }
        return sb.toString();
    }

    // ─────────────────────────────────────────────
    //  Нормализация (та же, что в русском парсере)
    // ─────────────────────────────────────────────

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

    private void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}