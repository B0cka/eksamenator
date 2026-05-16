package com.b0cka.serviceInterfase.impl;

import com.b0cka.dto.AnswerCheckDto;
import com.b0cka.dto.AnswerCheckedDto;
import com.b0cka.serviceInterfase.FipiAnswerCheckService;
import io.github.bonigarcia.wdm.WebDriverManager;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.openqa.selenium.*;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;

@Service
@Slf4j
public class FipiAnswerCheckServiceImpl implements FipiAnswerCheckService {

    private static final String FIPI_URL =
            "https://ege.fipi.ru/bank/index.php?proj=AF0ED3F2557F8FFC4C06F80B6803FD26";
    private static final long DELAY_MS = 300;
    private static final int MAX_RESTART_ATTEMPTS = 3;

    private WebDriver driver;
    private WebDriverWait wait;
    private final ReentrantLock lock = new ReentrantLock();

    // ─────────────────────────────────────────────
    //  Жизненный цикл браузера
    // ─────────────────────────────────────────────

    @PostConstruct
    public void init() {
        WebDriverManager.chromedriver().setup();
        startBrowser();
        log.info("✅ ChromeDriver запущен один раз при старте приложения");
    }

    @PreDestroy
    public void destroy() {
        quitBrowser();
        log.info("🛑 ChromeDriver остановлен при завершении приложения");
    }

    private void startBrowser() {
        ChromeOptions options = new ChromeOptions();
        options.addArguments("--disable-blink-features=AutomationControlled");
        options.addArguments("--start-maximized");
        options.addArguments("--disable-infobars");
        options.addArguments("--no-sandbox");
        options.addArguments("--disable-dev-shm-usage");
        // options.addArguments("--headless=new"); // раскомментируй для сервера

        driver = new ChromeDriver(options);
        wait = new WebDriverWait(driver, Duration.ofSeconds(15));
        log.info("🌐 Браузер запущен");
    }

    private void quitBrowser() {
        if (driver != null) {
            try {
                driver.quit();
            } catch (Exception e) {
                log.warn("⚠️ Ошибка при закрытии браузера: {}", e.getMessage());
            } finally {
                driver = null;
                wait = null;
            }
        }
    }

    /**
     * Перезапускает браузер если он упал.
     * Возвращает true если перезапуск прошел успешно.
     */
    private boolean restartBrowser() {
        log.warn("🔄 Попытка перезапустить браузер...");
        quitBrowser();
        try {
            startBrowser();
            log.info("✅ Браузер успешно перезапущен");
            return true;
        } catch (Exception e) {
            log.error("❌ Не удалось перезапустить браузер", e);
            return false;
        }
    }

    /**
     * Проверяет что браузер живой (не упал, не завис).
     */
    private boolean isBrowserAlive() {
        try {
            driver.getCurrentUrl();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    // ─────────────────────────────────────────────
    //  Основная логика
    // ─────────────────────────────────────────────

    @Override
    public List<AnswerCheckedDto> check(List<AnswerCheckDto> answerCheckDtos) {
        if (answerCheckDtos == null || answerCheckDtos.isEmpty()) return List.of();

        lock.lock();
        try {
            return doCheckAll(answerCheckDtos);
        } finally {
            lock.unlock();
        }
    }

    private List<AnswerCheckedDto> doCheckAll(List<AnswerCheckDto> answerCheckDtos) {
        List<AnswerCheckedDto> results = new ArrayList<>();

        for (AnswerCheckDto dto : answerCheckDtos) {
            AnswerCheckedDto result = checkWithRetry(dto);
            results.add(result);
            log.info("✓ FIPI: {} -> {}", dto.getExternalId(), result.isRight() ? "ВЕРНО" : "НЕВЕРНО");

            sleep(DELAY_MS);
        }

        return results;
    }

    /**
     * Пробует проверить одно задание.
     * Если браузер упал — перезапускает и пробует ещё раз (до MAX_RESTART_ATTEMPTS раз).
     */
    private AnswerCheckedDto checkWithRetry(AnswerCheckDto dto) {
        for (int attempt = 1; attempt <= MAX_RESTART_ATTEMPTS; attempt++) {
            try {
                // Если браузер не живой — сразу перезапускаем
                if (!isBrowserAlive()) {
                    log.warn("⚠️ Браузер мёртв перед проверкой {}, перезапускаем (попытка {}/{})",
                            dto.getExternalId(), attempt, MAX_RESTART_ATTEMPTS);
                    if (!restartBrowser()) break;
                }

                boolean ok = doCheck(dto.getExternalId(), dto.getAnswer());
                return AnswerCheckedDto.builder()
                        .externalId(dto.getExternalId())
                        .answer(dto.getAnswer())
                        .right(ok)
                        .build();

            } catch (WebDriverException e) {
                log.error("❌ WebDriver упал на задании {} (попытка {}/{}): {}",
                        dto.getExternalId(), attempt, MAX_RESTART_ATTEMPTS, e.getMessage());

                if (attempt < MAX_RESTART_ATTEMPTS) {
                    if (!restartBrowser()) break;
                }

            } catch (Exception e) {
                log.error("❌ Ошибка проверки задания {} (попытка {}/{})",
                        dto.getExternalId(), attempt, MAX_RESTART_ATTEMPTS, e);

                if (attempt < MAX_RESTART_ATTEMPTS) {
                    if (!restartBrowser()) break;
                }
            }
        }

        // Все попытки провалились
        log.error("🚫 Задание {} не удалось проверить после {} попыток",
                dto.getExternalId(), MAX_RESTART_ATTEMPTS);
        return AnswerCheckedDto.builder()
                .externalId(dto.getExternalId())
                .answer(dto.getAnswer())
                .right(false)
                .build();
    }

    // ─────────────────────────────────────────────
    //  Selenium логика
    // ─────────────────────────────────────────────

    private boolean doCheck(String externalId, String rawAnswer) throws InterruptedException {
        String answerToSend = normalizeAnswer(rawAnswer);
        JavascriptExecutor js = (JavascriptExecutor) driver;

        // Каждый раз переходим на страницу заново — браузер один, страница свежая
        driver.switchTo().defaultContent();
        driver.get(FIPI_URL);

        // ── Поле поиска по ID задания ──
        WebElement qidInput = findQidInput();

        if (qidInput == null || !qidInput.isDisplayed() || !qidInput.isEnabled()) {
            // Панель поиска свёрнута — открываем
            WebElement toggle = driver.findElement(
                    By.cssSelector("span.filter-button-img-link, i.filter-button-arrow"));
            js.executeScript("arguments[0].click();", toggle);
            sleep(300);
            qidInput = wait.until(ExpectedConditions.presenceOfElementLocated(By.name("qid")));
        }

        // Вводим ID задания и кликаем "Найти"
        js.executeScript("arguments[0].focus(); arguments[0].value = arguments[1];", qidInput, externalId);
        js.executeScript(
                "arguments[0].click();",
                driver.findElement(By.cssSelector("div.filter-button.button-find"))
        );

        // Переключаемся в iframe с заданием
        wait.until(ExpectedConditions.frameToBeAvailableAndSwitchToIt(By.id("questions_container")));

        // ── Поле для ввода ответа ──
        WebElement answerInput = findVisibleAnswerInput();

        if (answerInput != null) {
            js.executeScript(
                    "arguments[0].focus(); arguments[0].value = arguments[1];",
                    answerInput, answerToSend
            );
        } else {
            // Скрытый input (некоторые типы заданий)
            try {
                answerInput = driver.findElement(By.cssSelector("input[type='hidden'][name='answer']"));
            } catch (NoSuchElementException e) {
                log.warn("⚠️ Поле ответа не найдено для задания {}", externalId);
                return false;
            }
            js.executeScript("arguments[0].value = arguments[1];", answerInput, answerToSend);
        }

        // ── Фиксируем старый статус ──
        By statusLocator = By.cssSelector("span.task-status");
        String oldStatus = wait.until(
                ExpectedConditions.presenceOfElementLocated(statusLocator)
        ).getText().trim();

        // Кликаем "Ответить"
        WebElement answerButton = wait.until(
                ExpectedConditions.elementToBeClickable(By.cssSelector("span.answer-button"))
        );
        js.executeScript("arguments[0].click();", answerButton);

        // Ждём пока статус изменится
        new WebDriverWait(driver, Duration.ofSeconds(10)).until(drv -> {
            try {
                String txt = drv.findElement(statusLocator).getText().trim();
                return !txt.isEmpty() && !txt.equals(oldStatus);
            } catch (StaleElementReferenceException | NoSuchElementException e) {
                return false;
            }
        });

        String newStatus = driver.findElement(statusLocator).getText().trim().toUpperCase();
        log.debug("📊 Статус для {}: '{}'", externalId, newStatus);

        if (newStatus.contains("НЕВЕРНО")) return false;
        if (newStatus.contains("ВЕРНО"))   return true;
        if (newStatus.contains("РЕШЕНО"))  return true;
        return false;
    }

    // ─────────────────────────────────────────────
    //  Вспомогательные методы
    // ─────────────────────────────────────────────

    private WebElement findQidInput() {
        try {
            return driver.findElement(By.name("qid"));
        } catch (NoSuchElementException e) {
            return null;
        }
    }

    private WebElement findVisibleAnswerInput() {
        try {
            WebElement candidate = driver.findElement(By.cssSelector("input[name='answer']"));
            String type = candidate.getAttribute("type");
            if (candidate.isDisplayed() && (type == null || !type.equalsIgnoreCase("hidden"))) {
                return candidate;
            }
        } catch (NoSuchElementException ignored) {}
        return null;
    }

    private static String normalizeAnswer(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        String digits = s.replaceAll("[^0-9]", "");
        return digits.isEmpty() ? s : digits;
    }

    private void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}