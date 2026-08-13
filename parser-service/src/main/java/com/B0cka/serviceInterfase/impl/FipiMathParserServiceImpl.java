package com.B0cka.serviceInterfase.impl;

import com.B0cka.common.dto.FipiLoadRequestDto;
import com.B0cka.common.dto.FipiTaskDto;
import com.B0cka.common.dto.FipiAnswerType;
import com.B0cka.common.dto.FipiImageKind;
import com.B0cka.dto.FipiMathTaskDto;
import com.B0cka.common.dto.FipiTaskImageDto;
import com.B0cka.mapper.FipiTaskDtoMapper;
import com.B0cka.serviceInterfase.FipiImageStorage;
import com.B0cka.serviceInterfase.FipiMathParserService;
import io.github.bonigarcia.wdm.WebDriverManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jsoup.Jsoup;
import org.jsoup.nodes.DataNode;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.TextNode;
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
 * Ключевые отличия от русского парсера:
 *  1. Формулы — это MathJax. getText() их выбрасывает, поэтому снимается
 *     innerHTML целиком и разбирается Jsoup'ом.
 *  2. Из MathJax-рантайма (внутри iframe) вытаскивается исходный LaTeX —
 *     поле formulas. i-й элемент = i-й mjx-container в contentHtml.
 *  3. В плоском тексте (formulation) формулы заменяются на человекочитаемое
 *     описание из aria-label / data-semantic-speech, картинки — на [РИС N].
 *  4. Картинки ЗЕРКАЛИРУЮТСЯ через живую браузерную сессию (DDoS-Guard).
 *  5. По пиксельным размерам картинки делятся на FORMULA и FIGURE.
 *  6. sup/sub -> ^ и _.
 *  7. Тип ответа — по форме checkform{externalId}.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class FipiMathParserServiceImpl implements FipiMathParserService {

    private static final String DEFAULT_MATH_URL =
            "https://ege.fipi.ru/bank/index.php?proj=AC437B34557F88EA4115D2F374B0A07B";

    private static final String FIPI_BASE_URL = "https://ege.fipi.ru/bank/";

    private static final Pattern KES_CODE_PATTERN =
            Pattern.compile("\\b\\d+(?:\\.\\d+)+\\b");

    private static final int DEFAULT_MAX_PAGES = 3;
    private static final long RENDER_SETTLE_MS = 500;

    private static final int FIGURE_MIN_HEIGHT = 60;
    private static final int FIGURE_MIN_WIDTH = 350;

    private final FipiImageStorage imageStorage;
    private final FirefoxDriverFactory driverFactory;
    private final FipiTaskDtoMapper mapper;

    private final ImageBackgroundFlattener backgroundFlattener;

    @Value("${HEADLESS:true}")
    boolean headless;

    @Value("${fipi.images.mirror:true}")
    boolean mirrorImages;

    @Override
    public List<FipiTaskDto> loadTasks(FipiLoadRequestDto request) {
        Map<String, FipiMathTaskDto> result = new LinkedHashMap<>();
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

        WebDriver driver = driverFactory.create();
        driver.manage().timeouts().scriptTimeout(Duration.ofSeconds(30));
        WebDriverWait wait = new WebDriverWait(driver, Duration.ofSeconds(20));

        try {
            driver.get(targetUrl);
            wait.until(ExpectedConditions.presenceOfElementLocated(By.id("questions_container")));

            int currentPage = 1;
            while (currentPage < startPage) {
                if (!goToPage(driver, currentPage + 1)) {
                    log.warn("FIPI-MATH: не удалось домотать до страницы {}, остановились на {}",
                            startPage, currentPage);
                    return new ArrayList<>(result.values()).stream().map(mapper::toTaskDto).toList();
                }
                currentPage++;
            }

            int parsedPages = 0;
            while (parsedPages < maxPages) {
                log.info("FIPI-MATH: страница {}", currentPage);
                long startTime = System.currentTimeMillis();

                String pageHtml = grabQuestionsHtml(driver, wait);
                if (pageHtml == null) {
                    log.error("FIPI-MATH: не удалось снять HTML страницы {}, стоп", currentPage);
                    break;
                }

                // TeX и размеры — пока страница ещё открыта
                List<String> pageTex = readMathJaxTex(driver);
                Map<String, long[]> imageDims = readImageDimensions(driver);

                List<FipiMathTaskDto> pageTasks = parsePageHtml(pageHtml, imageDims, pageTex, request);

                if (mirrorImages) {
                    mirrorPageImages(driver, pageTasks, mirrorCache);
                }

                for (FipiMathTaskDto task : pageTasks) {
                    result.putIfAbsent(task.getExternalId(), task);
                }

                long duration = (System.currentTimeMillis() - startTime) / 1000;
                log.info("FIPI-MATH: страница {} — {} заданий за {} сек. (TeX: {})",
                        currentPage, pageTasks.size(), duration, pageTex.size());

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
        List<FipiMathTaskDto> taskDtos =  new ArrayList<>(result.values());
        return taskDtos.stream().map(mapper::toTaskDto).toList();
    }

    // ─────────────────────────────────────────────
    //  Selenium: съём HTML, TeX, размеров, пагинация
    // ─────────────────────────────────────────────

    private String grabQuestionsHtml(WebDriver driver, WebDriverWait wait) {
        try {
            wait.until(d -> readFirstQblockId(d) != null);
        } catch (TimeoutException e) {
            log.error("FIPI-MATH: блоки .qblock так и не появились");
            return null;
        }
        sleep(RENDER_SETTLE_MS);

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
     * Исходный LaTeX из рантайма MathJax v3.
     *
     * ВАЖНО: MathJax живёт ВНУТРИ iframe questions_container (формулы
     * рендерятся там), поэтому MathJax.startup.document.math читаем из
     * contentWindow фрейма, а не из top-документа.
     *
     * Порядок элементов в math[] совпадает с порядком mjx-container в DOM —
     * по этому индексу потом сопоставляем TeX с конкретным mjx-container.
     *
     * @return список TeX-строк; пустой список, если MathJax недоступен
     *         (тогда formulas у заданий будут пустыми — не смертельно)
     */
    @SuppressWarnings("unchecked")
    private List<String> readMathJaxTex(WebDriver driver) {
        try {
            Object res = ((JavascriptExecutor) driver).executeAsyncScript(
                    "var callback = arguments[arguments.length - 1];" +
                            "var fr = document.getElementById('questions_container');" +
                            "var doc = (fr && fr.contentDocument) ? fr.contentDocument : document;" +
                            "var win = (fr && fr.contentWindow) ? fr.contentWindow : window;" +
                            "try {" +
                            "  var MJ = win.MathJax || window.MathJax;" +
                            "  if (!MJ) { callback(['ERROR: No MathJax']); return; }" +
                            "  var mathItems = [];" +
                            "  if (MJ.startup && MJ.startup.document && MJ.startup.document.getMathItemsWithin) {" +
                            "    mathItems = MJ.startup.document.getMathItemsWithin(doc.body);" +
                            "  }" +
                            "  var result = [];" +
                            "  for (var i = 0; i < mathItems.length; i++) {" +
                            "    if (mathItems[i] && mathItems[i].math) {" +
                            "      result.push(mathItems[i].math);" +
                            "    }" +
                            "  }" +
                            "  if (result.length > 0) {" +
                            "    callback(result);" +
                            "  } else {" +
                            "    var containers = doc.querySelectorAll('mjx-container');" +
                            "    var domResult = [];" +
                            "    for (var j = 0; j < containers.length; j++) {" +
                            "      var c = containers[j];" +
                            "      var tex = c.getAttribute('data-latex');" +
                            "      if (!tex) {" +
                            "        var scriptEl = c.querySelector('script[type=\"math/tex\"]');" +
                            "        if (scriptEl) { tex = scriptEl.textContent; }" +
                            "      }" +
                            "      if (!tex) {" +
                            "        var mml = c.querySelector('math');" +
                            "        if (mml) { tex = mml.outerHTML; }" +
                            "      }" +
                            "      if (tex) { domResult.push(tex); }" +
                            "    }" +
                            "    if (domResult.length > 0) {" +
                            "      callback(domResult);" +
                            "    } else {" +
                            "      callback(['ERROR: Fallback failed. DOM containers: ' + containers.length]);" +
                            "    }" +
                            "  }" +
                            "} catch(e) { callback(['ERROR: JS Exception: ' + e.message]); }"
            );

            if (res instanceof List<?> list) {
                if (!list.isEmpty()) {
                    String first = String.valueOf(list.get(0));
                    if (first.startsWith("ERROR:")) {
                        log.error("FIPI-MATH: Ошибка получения LaTeX: {}", first);
                        return List.of();
                    }
                }
                log.info("FIPI-MATH: Успешно извлечено {} формул LaTeX", list.size());
                return list.stream().map(String::valueOf).toList();
            }
        } catch (Exception e) {
            log.warn("FIPI-MATH: не удалось снять TeX из MathJax: {}", e.getMessage());
        }
        return List.of();
    }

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
    //  Зеркалирование картинок
    // ─────────────────────────────────────────────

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

    private String downloadAndStore(WebDriver driver, String sourceUrl) {
        String dataUrl = fetchAsDataUrl(driver, sourceUrl);
        if (dataUrl == null) {
            sleep(300);
            dataUrl = fetchAsDataUrl(driver, sourceUrl);
        }
        if (dataUrl == null) {
            return null;
        }

        try {
            int comma = dataUrl.indexOf(',');
            String meta = dataUrl.substring("data:".length(), comma);
            String contentType = meta.split(";")[0];
            byte[] bytes = Base64.getDecoder().decode(dataUrl.substring(comma + 1));

            if (bytes.length == 0) {
                log.warn("FIPI-MATH: пустой ответ при скачивании {}", sourceUrl);
                return null;
            }

            ImageBackgroundFlattener.Result flat = backgroundFlattener.flatten(bytes, contentType);
            String fileName = buildFileName(sourceUrl, flat.contentType()); // ext станет png автоматически
            return imageStorage.store(fileName, flat.bytes(), flat.contentType());

        } catch (Exception e) {
            log.warn("FIPI-MATH: не удалось сохранить картинку {}: {}", sourceUrl, e.getMessage());
            return null;
        }
    }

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

    private void rewriteContentHtml(FipiMathTaskDto task) {
        if (task.getContentHtml() == null || task.getImages() == null || task.getImages().isEmpty()) {
            return;
        }
        Document doc = Jsoup.parseBodyFragment(task.getContentHtml(), FIPI_BASE_URL);
        Elements imgs = doc.body().select("img");
        List<FipiTaskImageDto> images = task.getImages();

        for (int i = 0; i < imgs.size() && i < images.size(); i++) {
            FipiTaskImageDto img = images.get(i);
            if (img.getUrl() != null && !img.getUrl().isBlank()) {
                String fileName = extractFileName(img.getUrl());
                imgs.get(i).attr("src", fileName);
            }
        }
        task.setContentHtml(doc.body().html());
    }

    private String extractFileName(String url) {
        int lastSlash = url.lastIndexOf('/');
        return lastSlash >= 0 ? url.substring(lastSlash + 1) : url;
    }

    // ─────────────────────────────────────────────
    //  Jsoup: разбор снятого HTML (офлайн, без браузера)
    // ─────────────────────────────────────────────

    private List<FipiMathTaskDto> parsePageHtml(String html, Map<String, long[]> imageDims,
                                                List<String> pageTex, FipiLoadRequestDto request) {
        List<FipiMathTaskDto> tasks = new ArrayList<>();

        Document doc = Jsoup.parse(html, FIPI_BASE_URL);

        // Глобальный список всех формул страницы в порядке следования в DOM.
        // Индекс элемента здесь == индексу в pageTex (порядок MathJax.startup.document.math).
        Elements allMjx = doc.select("mjx-container");
        if (!pageTex.isEmpty() && allMjx.size() != pageTex.size()) {
            log.warn("FIPI-MATH: число mjx-container ({}) != числу TeX ({}), " +
                    "сопоставление по индексу может быть неточным", allMjx.size(), pageTex.size());
        }

        Elements blocks = doc.select("div.qblock");
        log.info("FIPI-MATH: найдено блоков: {}", blocks.size());

        for (Element block : blocks) {
            String rawId = block.id();

            if (rawId == null || !rawId.startsWith("q") || rawId.length() < 2) {
                log.debug("FIPI-MATH: пропущен блок без id задания");
                continue;
            }
            String externalId = rawId.substring(1);

            try {
                FipiMathTaskDto dto = parseTaskBlock(doc, block, externalId, imageDims,
                        allMjx, pageTex, request);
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
                                           Elements allMjx, List<String> pageTex,
                                           FipiLoadRequestDto request) {
        Element cell = block.selectFirst("td.cell_0");
        if (cell == null) {
            cell = block;
        }

        // ── Подсказка банка (КЭС и пр.) ──
        String hint = "";
        Element hintEl = block.selectFirst("div.hint");
        if (hintEl != null) {
            hint = cleanText(hintEl.text());
        }
        String kes = extractKesCodes(hint);

        // ── LaTeX: собираем ДО клонирования, по оригинальным элементам, ──
        // сопоставляя каждый mjx-container с его глобальным индексом в allMjx.
        List<String> formulas = new ArrayList<>();
        for (Element mjx : cell.select("mjx-container")) {
            int idx = allMjx.indexOf(mjx);
            if (idx >= 0 && idx < pageTex.size()) {
                String tex = pageTex.get(idx);
                if (tex != null && !tex.isBlank()) {
                    formulas.add(tex);
                }
            }
        }

        // ── HTML-версия: чистим служебное, absolutize картинки, метаданные ──
        Element htmlClone = cell.clone();
        htmlClone.select("div.hint, script, style, noscript").remove();

        // ДОБАВЛЯЕМ СЧЕТЧИК
        int imgIdx = 0;

        List<FipiTaskImageDto> images = new ArrayList<>();
        for (Element img : htmlClone.select("img")) {
            imgIdx++; // Увеличиваем номер

            String abs = img.absUrl("src");
            if (abs.isBlank()) {
                abs = img.attr("src");
            }
            img.attr("src", abs);

            long[] wh = imageDims.get(abs);
            int w = wh == null ? 0 : (int) wh[0];
            int h = wh == null ? 0 : (int) wh[1];

            images.add(FipiTaskImageDto.builder()
                    .url(abs)
                    .sourceUrl(abs)
                    .width(w)
                    .height(h)
                    .kind(classifyImage(w, h))
                    .mirrored(false)
                    .position(imgIdx)
                    .build());
        }

        // МАГИЯ ТУТ: Заменяем мусорные <mjx-container> на исходный MathML!
        if (formulas.isEmpty()) {
            log.error("FIPI-MATH: ВНИМАНИЕ! Список формул ПУСТ для задания {}. Замена не сработает!", externalId);
        } else {
            log.info("FIPI-MATH: Для задания {} найдено {} формул MathML. Заменяем...", externalId, formulas.size());
        }

        int formulaIdx = 0;
        for (Element mjx : htmlClone.select("mjx-container")) {
            if (formulaIdx < formulas.size()) {
                String mathMl = formulas.get(formulaIdx);
                // Убираем префикс m: чтобы MathJax/KaTeX на фронте и ИИ съели его без проблем
                mathMl = mathMl.replace("<m:", "<").replace("</m:", "</");
                // Оборачиваем в \( ... \)
                // Добавь импорт: import org.jsoup.nodes.DataNode;
                mjx.replaceWith(new DataNode(mathMl));
                formulaIdx++;
            }
        }

        String contentHtml = htmlClone.html();

        // ── Текстовая версия (для ИИ): передаем MathML как есть, выкидываем мусорный HTML ──
        Element textClone = htmlClone.clone();

        // Убираем теги форматирования, оставляя их содержимое (текст и <math>)
        textClone.select("p, span, div, br, font").unwrap();

        // Заменяем картинки на маркеры
        int imgNum = 0;
        for (Element img : textClone.select("img")) {
            imgNum++;
            img.replaceWith(new TextNode(" [РИС " + imgNum + "] "));
        }

        // Собираем строку для ИИ и сжимаем пробелы, чтобы сэкономить токены
        String formulation = textClone.html()
                .replaceAll("&nbsp;", " ")
                .replaceAll("\\s+", " ")
                .trim();

        if (formulation.isBlank() && images.isEmpty()) {
            log.warn("FIPI-MATH: пустой блок {}, пропущен", externalId);
            return null;
        }

        String options = extractVariants(block);
        FipiAnswerType answerType = detectAnswerType(doc, externalId, block);

        log.info("KES - {}", kes);

        return FipiMathTaskDto.builder()
                .grade(request.getGrade())
                .subject(request.getSubject())
                .externalId(externalId)
                .formulation(formulation)
                .contentHtml(contentHtml)
                .images(images)
                .formulas(formulas)
                .options(options)
                .answerType(answerType)
                .hint(hint)
                .kes(kes)
                .taskType("FIPI")
                .source("FIPI")
                .build();
    }

    /**
     * Человекочитаемое описание формулы из MathJax-контейнера.
     * MathJax (через SRE) сам генерит текст в data-semantic-speech /
     * aria-label — берём его вместо каши из invisible Unicode-символов.
     */
    /**
     * Человекочитаемое описание формулы из MathJax-контейнера.
     *
     * Приоритет источников:
     *  1. data-semantic-speech-none — чистый текст без XML-марков (лучший вариант)
     *  2. aria-label из mjx-speech — с вычисткой тегов
     *  3. data-semantic-speech — с вычисткой тегов
     *  4. Видимый текст из mjx-math — символы как есть (√9x−47=4)
     */
    private String extractFormulaSpeech(Element mjx) {
        // 1. Лучший вариант: чистый текст без разметки
        String speech = mjx.attr("data-semantic-speech-none");
        if (!speech.isBlank()) {
            return speech.trim();
        }

        // 2. aria-label из mjx-speech (может содержать XML-теги)
        Element s = mjx.selectFirst("mjx-speech");
        if (s != null) {
            speech = s.attr("aria-label");
            if (!speech.isBlank()) {
                speech = speech.replaceAll(",\\s*math$", "").trim();
                speech = stripSreTags(speech);
                if (!speech.isBlank()) {
                    return speech;
                }
            }
        }

        // 3. data-semantic-speech (точно содержит XML-теги)
        speech = mjx.attr("data-semantic-speech");
        if (!speech.isBlank()) {
            speech = stripSreTags(speech);
            if (!speech.isBlank()) {
                return speech;
            }
        }

        // 4. Фоллбек: видимые символы из mjx-math
        Element math = mjx.selectFirst("mjx-math");
        if (math != null) {
            String visible = stripInvisibleChars(math.text());
            if (!visible.isBlank()) {
                return visible;
            }
        }

        return "";
    }

    /** Убирает XML-теги SRE: <mark/>, <say-as>, <break/>, <prosody> и т.д. */
    private String stripSreTags(String s) {
        return s.replaceAll("<[^>]+>", "")
                .replaceAll("\\s+", " ")
                .trim();
    }

    /** Убирает невидимые Unicode-символы MathJax */
    private String stripInvisibleChars(String s) {
        return s
                .replace("\u2061", "")   // FUNCTION APPLICATION (⁡)
                .replace("\u2062", "")   // INVISIBLE TIMES (⁢)
                .replace("\u2063", "")   // INVISIBLE SEPARATOR
                .replace("\u2064", "")   // INVISIBLE PLUS
                .replace("\u2009", "")   // THIN SPACE
                .replace("\u200A", "")   // HAIR SPACE
                .replace("\u00A0", " ")  // NBSP → обычный пробел
                .replaceAll("\\s+", " ")
                .trim();
    }
    private FipiImageKind classifyImage(int width, int height) {
        if (width <= 0 || height <= 0) {
            return FipiImageKind.UNKNOWN;
        }
        if (height >= FIGURE_MIN_HEIGHT || width >= FIGURE_MIN_WIDTH) {
            return FipiImageKind.FIGURE;
        }
        return FipiImageKind.FORMULA;
    }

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

    private String extractTextPreserveLines(Element el) {
        Element c = el.clone();

        c.select("p, li, div.left_margin").prepend("\\n");
        c.select("br").append("\\n");
        c.select("tr").prepend("\\n");
        c.select("td, th").append(" | ");

        c.select("sup").prepend("^");
        c.select("sub").prepend("_");

        String text = c.text()
                .replace("\\n", "\n")
                .replace("Свернуть", "")
                .replace("Развернуть", "")
                .replace("Показать", "")
                .replace("Скрыть", "");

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
    //  Нормализация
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