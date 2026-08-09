package com.B0cka.serviceInterfase.impl;

import com.B0cka.common.dto.FipiLoadRequestDto;
import com.B0cka.common.dto.FipiTaskDto;
import com.B0cka.common.dto.FipiAnswerType;
import com.B0cka.common.dto.FipiImageKind;
import com.B0cka.common.dto.FipiTaskImageDto;
import com.B0cka.dto.FipiMathTaskDto;
import com.B0cka.mapper.FipiTaskDtoMapper;
import com.B0cka.serviceInterfase.FipiImageStorage;
import com.B0cka.serviceInterfase.FipiRussianParserService;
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
 * Парсер заданий по РУССКОМУ ЯЗЫКУ из открытого банка ФИПИ (ЕГЭ).
 *
 * Ключевые особенности русского парсера (по аналогии с математическим):
 *  1. Нет MathJax/LaTeX формул — только текст и картинки-иллюстрации.
 *  2. Есть ОБЩИЕ ТЕКСТЫ для чтения (блоки без id), которые относятся к нескольким заданиям.
 *     Эти тексты сохраняются в taskText у каждого связанного задания.
 *  3. Картинки ЗЕРКАЛИРУЮТСЯ через живую браузерную сессию (DDoS-Guard).
 *  4. По пиксельным размерам картинки делятся на FORMULA (мелкие) и FIGURE (крупные иллюстрации).
 *  5. Тип ответа определяется по форме checkform{externalId} внутри iframe.
 *  6. Сохраняется contentHtml с полным форматированием для отображения на фронте.
 *  7. formulation — плоский текст для ИИ, где картинки заменены на [РИС N].
 *  8. sup/sub теги конвертируются в ^ и _ для читаемости в плоском тексте.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class FipiRussianParserServiceImpl implements FipiRussianParserService {

    private static final String DEFAULT_RUSSIAN_URL =
            "https://ege.fipi.ru/bank/index.php?proj=AF0ED3F2557F8FFC4C06F80B6803FD26";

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

    @Value("${HEADLESS:true}")
    boolean headless;

    @Value("${fipi.images.mirror:true}")
    boolean mirrorImages;

    @Override
    public List<FipiTaskDto> loadTasks(FipiLoadRequestDto request) {
        Map<String, FipiRussianTaskWrapper> result = new LinkedHashMap<>();
        Map<String, String> mirrorCache = new HashMap<>();

        String targetUrl = (request.getProjectUrl() == null || request.getProjectUrl().isBlank())
                ? DEFAULT_RUSSIAN_URL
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

            // Мотаем до стартовой страницы
            int currentPage = 1;
            if (startPage > 1) {
                log.info("FIPI-RUS: переход со страницы 1 на страницу {}", startPage);
                while (currentPage < startPage) {
                    if (!goToPage(driver, currentPage + 1)) {
                        log.warn("FIPI-RUS: не удалось перейти на страницу {}, остановились на {}",
                                currentPage + 1, currentPage);
                        return buildResult(result);
                    }
                    currentPage++;
                    log.debug("FIPI-RUS: успешно перешли на страницу {}", currentPage);
                }
            }

            // Накопленный общий текст для чтения
            String pendingSharedText = null;

            int parsedPages = 0;
            while (parsedPages < maxPages) {
                log.info("FIPI-RUS: обработка страницы {} (всего лимит {})", currentPage, maxPages);
                long startTime = System.currentTimeMillis();

                String pageHtml = grabQuestionsHtml(driver, wait);
                if (pageHtml == null) {
                    log.error("FIPI-RUS: не удалось снять HTML страницы {}, стоп", currentPage);
                    break;
                }

                // Размеры картинок — пока страница ещё открыта (важно для классификации)
                Map<String, long[]> imageDims = readImageDimensions(driver);

                List<FipiRussianTaskWrapper> pageTasks = parsePageHtml(pageHtml, imageDims, request, pendingSharedText);

                if (mirrorImages) {
                    mirrorPageImages(driver, pageTasks, mirrorCache);
                }

                for (FipiRussianTaskWrapper wrapper : pageTasks) {
                    if (wrapper.isSharedTextBlock()) {
                        // Обновляем текущий общий текст
                        pendingSharedText = wrapper.getSharedText();
                        log.info("FIPI-RUS: обновлён общий текст, длина={}", 
                                pendingSharedText != null ? pendingSharedText.length() : 0);
                    } else {
                        // Прикрепляем актуальный общий текст к заданию
                        wrapper.setSharedText(pendingSharedText);
                        result.putIfAbsent(wrapper.getExternalId(), wrapper);
                    }
                }

                long duration = (System.currentTimeMillis() - startTime) / 1000;
                log.info("FIPI-RUS: страница {} — {} заданий за {} сек.",
                        currentPage, pageTasks.stream().filter(t -> !t.isSharedTextBlock()).count(), duration);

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
        return buildResult(result);
    }

    private List<FipiTaskDto> buildResult(Map<String, FipiRussianTaskWrapper> result) {
        return result.values().stream()
                .map(wrapper -> {
                    FipiTaskDto dto = mapper.toTaskDto(wrapper.getTaskDto());
                    // Прикрепляем общий текст для чтения (если есть)
                    if (wrapper.getSharedText() != null && !wrapper.getSharedText().isBlank()) {
                        dto.setTaskText(wrapper.getSharedText());
                    }
                    return dto;
                })
                .toList();
    }

    // ─────────────────────────────────────────────
    //  Selenium: съём HTML, размеров, пагинация
    // ─────────────────────────────────────────────

    private String grabQuestionsHtml(WebDriver driver, WebDriverWait wait) {
        try {
            wait.until(d -> readFirstQblockId(d) != null);
        } catch (TimeoutException e) {
            log.error("FIPI-RUS: блоки .qblock так и не появились");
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
            log.warn("FIPI-RUS: не все картинки догрузились за 10 сек, размеры могут быть неполными");
        }

        return (String) ((JavascriptExecutor) driver).executeScript(
                "var fr = document.getElementById('questions_container');" +
                        "var doc = (fr && fr.contentDocument) ? fr.contentDocument : document;" +
                        "return doc.body ? doc.body.innerHTML : null;"
        );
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
            log.warn("FIPI-RUS: не удалось прочитать размеры картинок: {}", e.getMessage());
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
            log.warn("FIPI-RUS: контент не сменился за 10 сек после клика на страницу {}", pageNum);
        }
        return true;
    }

    // ─────────────────────────────────────────────
    //  Зеркалирование картинок
    // ─────────────────────────────────────────────

    private void mirrorPageImages(WebDriver driver, List<FipiRussianTaskWrapper> tasks,
                                  Map<String, String> mirrorCache) {
        int ok = 0;
        int failed = 0;

        for (FipiRussianTaskWrapper wrapper : tasks) {
            if (wrapper.isSharedTextBlock()) {
                continue;
            }
            FipiMathTaskDto task = wrapper.getTaskDto();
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
                        log.error("FIPI-RUS: задание {} — КАРТИНКА не скачалась ({}), " +
                                "задание без неё нечитабельно", task.getExternalId(), sourceUrl);
                    }
                }
            }

            if (anyMirrored) {
                rewriteContentHtml(task);
            }
        }

        if (ok + failed > 0) {
            log.info("FIPI-RUS: зеркалирование картинок — ок {}, не удалось {}", ok, failed);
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
                log.warn("FIPI-RUS: пустой ответ при скачивании {}", sourceUrl);
                return null;
            }

            String fileName = buildFileName(sourceUrl, contentType);
            return imageStorage.store(fileName, bytes, contentType);

        } catch (Exception e) {
            log.warn("FIPI-RUS: не удалось сохранить картинку {}: {}", sourceUrl, e.getMessage());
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
                log.warn("FIPI-RUS: fetch {} -> {}", url, s);
                return null;
            }
            return s;
        } catch (Exception e) {
            log.warn("FIPI-RUS: fetch {} упал: {}", url, e.getMessage());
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

    private List<FipiRussianTaskWrapper> parsePageHtml(String html, Map<String, long[]> imageDims,
                                                       FipiLoadRequestDto request, String pendingSharedText) {
        List<FipiRussianTaskWrapper> wrappers = new ArrayList<>();

        Document doc = Jsoup.parse(html, FIPI_BASE_URL);
        Elements blocks = doc.select("div.qblock");
        log.info("FIPI-RUS: найдено блоков: {}", blocks.size());

        String currentSharedText = pendingSharedText;

        for (Element block : blocks) {
            String rawId = block.id();

            // Блок без id — это общий текст для чтения
            if (rawId == null || rawId.isBlank()) {
                String sharedText = extractSharedText(block);
                if (sharedText != null && !sharedText.isBlank()) {
                    currentSharedText = normalizeBlock(sharedText);
                    log.info("FIPI-RUS: захвачен общий текст, длина={}", currentSharedText.length());
                }
                wrappers.add(FipiRussianTaskWrapper.sharedText(currentSharedText));
                continue;
            }

            // Блок с id — задание
            if (!rawId.startsWith("q") || rawId.length() < 2) {
                log.debug("FIPI-RUS: пропущен блок без id задания");
                continue;
            }
            String externalId = rawId.substring(1);

            try {
                FipiMathTaskDto dto = parseTaskBlock(doc, block, externalId, imageDims, request);
                if (dto != null) {
                    wrappers.add(FipiRussianTaskWrapper.task(dto, currentSharedText));
                }
            } catch (Exception e) {
                log.error("FIPI-RUS: ошибка разбора блока {}: {}", externalId, e.getMessage(), e);
            }
        }
        return wrappers;
    }

    private String extractSharedText(Element block) {
        Element cell = block.selectFirst("td.cell_0");
        if (cell == null) {
            cell = block;
        }

        // Убираем служебные элементы
        Element clone = cell.clone();
        clone.select("div.hint, script, style, noscript").remove();
        
        // Сохраняем структуру: абзацы, списки, переносы строк
        clone.select("p").append("\n\n");
        clone.select("br").append("\n");
        clone.select("li").append("\n");
        clone.select("div.left_margin").prepend("\n").append("\n");
        
        // Конвертируем sup/sub для читаемости
        clone.select("sup").prepend("^");
        clone.select("sub").prepend("_");

        // Собираем текст, сохраняя переносы строк
        String text = clone.text()
                .replaceAll("(?i)Прочитайте\\s+текст\\s+и\\s+выполните\\s+задания\\.?\\s*", "")
                .replaceAll("(?i)Свернуть|Развернуть|Показать|Скрыть", "")
                .replaceAll("\\n{3,}", "\n\n")  // Не больше 2 переносов подряд
                .trim();

        return text.isBlank() ? null : text;
    }

    private FipiMathTaskDto parseTaskBlock(Document doc, Element block, String externalId,
                                           Map<String, long[]> imageDims,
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

        // ── HTML-версия: чистим служебное, absolutize картинки ──
        Element htmlClone = cell.clone();
        htmlClone.select("div.hint, script, style, noscript").remove();

        int imgIdx = 0;
        List<FipiTaskImageDto> images = new ArrayList<>();
        for (Element img : htmlClone.select("img")) {
            imgIdx++;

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

        String contentHtml = htmlClone.html();

        // ── Текстовая версия (для ИИ): передаем текст с сохранением структуры ──
        Element textClone = htmlClone.clone();

        // Сохраняем структуру абзацев и переносов
        textClone.select("p").append("\n\n");
        textClone.select("br").append("\n");
        textClone.select("li").append("\n");
        textClone.select("div.left_margin").prepend("\n").append("\n");
        
        // Конвертируем sup/sub в ^ и _ для читаемости (как в математическом парсере)
        textClone.select("sup").prepend("^");
        textClone.select("sub").prepend("_");

        // Убираем теги форматирования, оставляя их содержимое
        textClone.select("span, font").unwrap();
        
        // Заменяем картинки на маркеры [РИС N]
        int imgNum = 0;
        for (Element img : textClone.select("img")) {
            imgNum++;
            img.replaceWith(new TextNode(" [РИС " + imgNum + "] "));
        }

        // Собираем строку для ИИ и нормализуем пробелы, но сохраняем переносы
        String formulation = textClone.text()
                .replaceAll("&nbsp;", " ")
                .replaceAll("[ \\t]+", " ")
                .replaceAll("\\n{3,}", "\n\n")
                .trim();

        if (formulation.isBlank() && images.isEmpty()) {
            log.warn("FIPI-RUS: пустой блок {}, пропущен", externalId);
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
                .options(options)
                .answerType(answerType)
                .hint(hint)
                .kes(kes)
                .taskType("FIPI")
                .source("FIPI")
                .formulas(List.of())
                .build();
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

        t = t.replaceAll("[ \t]+", " ");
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

    /**
     * Обёртка для передачи общего текста вместе с заданием.
     * Аналогично FipiMathTaskDtoWrapper из математического парсера.
     */
    private static class FipiRussianTaskWrapper {
        private final FipiMathTaskDto taskDto;
        private String sharedText;  // mutable для обновления при парсинге
        private final boolean isSharedTextBlock;

        private FipiRussianTaskWrapper(FipiMathTaskDto taskDto, String sharedText, boolean isSharedTextBlock) {
            this.taskDto = taskDto;
            this.sharedText = sharedText;
            this.isSharedTextBlock = isSharedTextBlock;
        }

        static FipiRussianTaskWrapper sharedText(String text) {
            return new FipiRussianTaskWrapper(null, text, true);
        }

        static FipiRussianTaskWrapper task(FipiMathTaskDto dto, String sharedText) {
            return new FipiRussianTaskWrapper(dto, sharedText, false);
        }

        FipiMathTaskDto getTaskDto() {
            return taskDto;
        }

        String getExternalId() {
            return taskDto != null ? taskDto.getExternalId() : null;
        }

        String getSharedText() {
            return sharedText;
        }

        void setSharedText(String sharedText) {
            this.sharedText = sharedText;
        }

        boolean isSharedTextBlock() {
            return isSharedTextBlock;
        }
    }
}
