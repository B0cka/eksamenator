package com.b0cka.serviceInterfase.impl;

import com.b0cka.dto.FipiLoadRequestDto;
import com.b0cka.dto.TaskDto;
import com.b0cka.serviceInterfase.FipiParserService;
import io.github.bonigarcia.wdm.WebDriverManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jsoup.select.Elements;
import org.openqa.selenium.*;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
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

    @Override
    public List<TaskDto> loadTasks(FipiLoadRequestDto request) {
        List<TaskDto> result = new ArrayList<>();

        String targetUrl = (request.getProjectUrl() == null || request.getProjectUrl().isBlank())
                ? DEFAULT_FIPI_URL
                : request.getProjectUrl();

        int maxPages = (request.getMaxPages() == null || request.getMaxPages() <= 0)
                ? 3
                : request.getMaxPages();

        WebDriverManager.chromedriver().setup();

        ChromeOptions options = new ChromeOptions();
        options.addArguments("--disable-blink-features=AutomationControlled");
        boolean HEADLESS = false;

        if (HEADLESS) {
            options.addArguments("--headless=new");
            options.addArguments("--disable-gpu");
            options.addArguments("--no-sandbox");
        } else {
            options.addArguments("--start-maximized");
        }

        WebDriver driver = new ChromeDriver(options);
        WebDriverWait wait = new WebDriverWait(driver, Duration.ofSeconds(20));

        try {
            driver.get(targetUrl);
            wait.until(ExpectedConditions.presenceOfElementLocated(By.id("questions_container")));

            int currentPage = 1;
            boolean hasNextPage = true;

            while (hasNextPage && currentPage <= maxPages) {
                log.info("FIPI: страница {}", currentPage);
                long startTime = System.currentTimeMillis();

                switchToQuestionsContext(driver, wait);

                List<WebElement> blocks = driver.findElements(By.className("qblock"));
                log.info("FIPI: найдено блоков на странице {}: {}", currentPage, blocks.size());

                for (WebElement block : blocks) {
                    try {
                        ParsedFipiTask parsed = parseFipiTask(block);

                        if (parsed.externalId() == null || parsed.externalId().isBlank()) {
                            log.warn("FIPI SKIP (no externalId)");
                            continue;
                        }

                        TaskDto dto = buildTaskDto(request, parsed);
                        result.add(dto);

                        log.info("FIPI Parsed extId={} formulation='{}' questionsLen={}",
                                parsed.externalId(),
                                parsed.formulation().length() > 80
                                        ? parsed.formulation().substring(0, 80) + "..."
                                        : parsed.formulation(),
                                parsed.questions() != null ? parsed.questions().length() : 0
                        );

                    } catch (Exception e) {
                        log.error("Ошибка при чтении блока FIPI HTML: {}", e.getMessage(), e);
                    }
                }

                long duration = (System.currentTimeMillis() - startTime) / 1000;
                log.info("FIPI: страница {} обработана за {} сек.", currentPage, duration);

                driver.switchTo().defaultContent();

                int nextPage = currentPage + 1;
                String xpath = "//li[contains(@class, 'button') and @p='" + nextPage + "']";
                List<WebElement> buttons = driver.findElements(By.xpath(xpath));

                if (buttons.isEmpty()) {
                    log.info("FIPI: кнопка {} не найдена, парсинг завершён", nextPage);
                    hasNextPage = false;
                    break;
                }

                WebElement nextButton = buttons.get(0);
                ((JavascriptExecutor) driver)
                        .executeScript("arguments[0].scrollIntoView({block: 'center'});", nextButton);
                ((JavascriptExecutor) driver)
                        .executeScript("arguments[0].click();", nextButton);

                Thread.sleep(2000);
                currentPage++;
            }

            if (currentPage > maxPages) {
                log.info("FIPI: достигнут лимит страниц {}", maxPages);
            }

        } catch (Exception e) {
            log.error("Ошибка в процессе парсинга ФИПИ", e);
        } finally {
            try {
                driver.quit();
            } catch (Exception ignored) {
            }
        }

        log.info("FIPI: всего задач собрано {}", result.size());
        return result;
    }

    private TaskDto buildTaskDto(FipiLoadRequestDto request, ParsedFipiTask parsed) {
        return TaskDto.builder()
                .grade(request.getGrade())
                .subject(request.getSubject())
                .externalId(parsed.externalId())
                .formulation(parsed.formulation())
                .taskText("")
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

        String formulation = "";
        String questions = "";

        try {
            WebElement cell = block.findElement(By.cssSelector("td.cell_0"));

            JavascriptExecutor js = (JavascriptExecutor) ((WrapsDriver) block).getWrappedDriver();
            String html = (String) js.executeScript("return arguments[0].innerHTML;", cell);

            if (html != null && !html.isBlank()) {
                org.jsoup.nodes.Document parsed = org.jsoup.Jsoup.parse("<td>" + html + "</td>");
                org.jsoup.nodes.Element td = parsed.selectFirst("td");

                List<String> parts = new ArrayList<>();

                if (td != null) {
                    Elements paragraphs = td.select("p");

                    log.info("FIPI DEBUG extId={} paragraphsCount={}", externalId, paragraphs.size());

                    for (int i = 0; i < paragraphs.size(); i++) {
                        String txt = normalizeBlock(paragraphs.get(i).text());
                        log.info("FIPI DEBUG extId={} paragraph[{}]={}", externalId, i, txt);

                        if (!txt.isBlank()) {
                            parts.add(txt);
                        }
                    }

                    if (!parts.isEmpty()) {
                        formulation = parts.get(0);

                        if (parts.size() > 1) {
                            StringBuilder rest = new StringBuilder();
                            for (int i = 1; i < parts.size(); i++) {
                                if (!parts.get(i).isBlank()) {
                                    if (!rest.isEmpty()) rest.append("\n\n");
                                    rest.append(parts.get(i));
                                }
                            }
                            questions = rest.toString();
                        }
                    } else {
                        // fallback: если <p> почему-то нет, берём просто текст td
                        String full = normalizeBlock(td.text());
                        formulation = full;
                        questions = "";
                        log.warn("FIPI DEBUG extId={} no <p> tags parsed, fallback to td.text()", externalId);
                    }
                }
            }
        } catch (Exception e) {
            log.error("FIPI DEBUG extId={} parseFipiTask error: {}", externalId, e.getMessage(), e);
        }

        if (formulation.isBlank()) {
            formulation = extractQuestionText(block);
        }

        return new ParsedFipiTask(
                externalId,
                hint,
                normalizeBlock(formulation),
                normalizeBlock(questions)
        );
    }

    private String extractQuestionText(WebElement block) {
        String text;
        try {
            WebElement cell0 = block.findElement(By.className("cell_0"));
            text = cell0.getText();
        } catch (NoSuchElementException e) {
            text = block.getText();
        }

        if (text == null || text.isBlank()) {
            return "[Текст пустой]";
        }

        text = text.replace("Свернуть", "")
                .replace("Развернуть", "")
                .replace("Показать", "")
                .replace("Скрыть", "");

        return normalizeBlock(text);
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
            String questions
    ) {}
}