package com.B0cka.garb.fipi; // поправь пакет

import io.github.bonigarcia.wdm.WebDriverManager;
import org.openqa.selenium.*;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.sql.*;
import java.time.Duration;
import java.util.List;

public class FipiToPostgres {

    // ====== НАСТРОЙКИ БД ======
    private static final String DB_URL  = "jdbc:postgresql://localhost:5432/ege";
    private static final String DB_USER = "postgres";
    private static final String DB_PASS = "postgres";

    private static final String FIPI_URL =
            "https://ege.fipi.ru/bank/index.php?proj=AF0ED3F2557F8FFC4C06F80B6803FD26";

    public static void main(String[] args) {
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

        try (Connection conn = DriverManager.getConnection(DB_URL, DB_USER, DB_PASS)) {
            conn.setAutoCommit(true);
            initSchema(conn);

            WebDriver driver = new ChromeDriver(options);
            try {
                driver.get(FIPI_URL);
                WebDriverWait wait = new WebDriverWait(driver, Duration.ofSeconds(20));
                wait.until(ExpectedConditions.presenceOfElementLocated(By.id("questions_container")));

                int currentPage = 1;
                boolean hasNextPage = true;

                while (hasNextPage) {
                    System.out.println("\n--- Страница " + currentPage + " ---");
                    long startTime = System.currentTimeMillis();

                    switchToQuestionsContext(driver, wait);
                    List<WebElement> blocks = driver.findElements(By.className("qblock"));
                    System.out.println("Найдено блоков: " + blocks.size());

                    for (WebElement block : blocks) {
                        try {
                            String rawId = block.getAttribute("id");

                            if (rawId == null || rawId.isBlank()) {

                                String preview = extractQuestionText(block);
                                System.out.println("SKIP (no id): " +
                                        (preview.length() > 60 ? preview.substring(0, 60) + "..." : preview));
                                continue;
                            }

                            String cleanId = rawId.startsWith("q") ? rawId.substring(1) : rawId;

                            String questionText = extractQuestionText(block);
                            String canon = canonicalize(questionText);
                            String curUrl = driver.getCurrentUrl();

                            insertFipiTask(conn, cleanId, curUrl, questionText, canon);

                            System.out.println(String.format(
                                    "FIPI ID: %-10s | %s",
                                    cleanId,
                                    (questionText.length() > 80
                                            ? questionText.substring(0, 80) + "..."
                                            : questionText)
                            ));

                        } catch (Exception e) {
                            System.err.println("Ошибка при чтении блока HTML: " + e.getMessage());
                            e.printStackTrace();
                        }
                    }
                    long duration = (System.currentTimeMillis() - startTime) / 1000;
                    System.out.println("⏱️ Страница обработана за " + duration + " сек.");

                    driver.switchTo().defaultContent();
                    int nextPage = currentPage + 1;
                    String xpath = "//li[contains(@class, 'button') and @p='" + nextPage + "']";
                    List<WebElement> buttons = driver.findElements(By.xpath(xpath));

                    if (buttons.isEmpty()) {
                        System.out.println("🏁 Кнопка " + nextPage + " не найдена. Парсинг завершен.");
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

            } catch (Exception e) {
                System.err.println("Ошибка в процессе парсинга ФИПИ: " + e.getMessage());
                e.printStackTrace();
            } finally {
                System.out.println("Закрываю драйвер...");
                try {
                    driver.quit();
                } catch (Exception ignored) {}
            }

        } catch (Exception dbEx) {
            System.err.println("Ошибка подключения к БД или инициализации схемы: " + dbEx.getMessage());
            dbEx.printStackTrace();
        }
    }

    private static String extractQuestionText(WebElement block) {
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

        text = text.replace("\r", " ").replace("\n", " ");
        text = text.replaceAll("\\s+", " ").trim();

        return text.isEmpty() ? "[Текст пустой]" : text;
    }

    private static void initSchema(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement()) {
            String createTable = """
                CREATE TABLE IF NOT EXISTS ege_tasks (
                    id           BIGSERIAL PRIMARY KEY,
                    source       TEXT NOT NULL,
                    url          TEXT NOT NULL,
                    external_id  TEXT,
                    text_raw     TEXT NOT NULL,
                    text_canon   TEXT NOT NULL,
                    answer       TEXT,
                    explanation  TEXT,
                    created_at   TIMESTAMPTZ DEFAULT now()
                );
                """;
            st.execute(createTable);
        }
    }

    private static void switchToQuestionsContext(WebDriver driver, WebDriverWait wait) {
        driver.switchTo().defaultContent();
        List<WebElement> frames = driver.findElements(By.id("questions_container"));
        if (!frames.isEmpty()) {
            driver.switchTo().frame(frames.get(0));
            try {
                wait.until(ExpectedConditions.presenceOfElementLocated(By.className("qblock")));
            } catch (Exception ignored) {}
        } else {
            System.out.println("Фрейм questions_container не найден, ищем в корне...");
        }
    }

    private static void insertFipiTask(Connection conn, String externalId, String url,
                                       String textRaw, String textCanon) throws SQLException {
        String sql = """
            INSERT INTO ege_tasks (source, url, external_id, text_raw, text_canon)
            VALUES ('FIPI', ?, ?, ?, ?)
            """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, url);
            ps.setString(2, externalId);
            ps.setString(3, textRaw);
            ps.setString(4, textCanon);
            ps.executeUpdate();
        }
    }

    private static String canonicalize(String text) {
        if (text == null) return "";
        String s = text;
        s = s.replace("\u00AD", "")
                .replace("\u00A0", " ")
                .replace("\u200B", "");
        s = s.toLowerCase();
        s = s.replaceAll("[«»\"'()\\[\\]]", " ");
        s = s.replaceAll("\\d+", "0");
        s = s.replaceAll("[.,:;!?]", " ");
        s = s.replaceAll("\\s+", " ").trim();
        return s;
    }
}