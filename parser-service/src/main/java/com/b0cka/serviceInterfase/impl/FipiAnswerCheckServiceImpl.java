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
    private static final long DELAY_MS = 500;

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
        log.info("✅ ChromeDriver запущен");
    }

    @PreDestroy
    public void destroy() {
        quitBrowser();
        log.info("🛑 ChromeDriver остановлен");
    }

    private void startBrowser() {
        ChromeOptions options = new ChromeOptions();
        options.addArguments("--disable-blink-features=AutomationControlled");
        options.addArguments("--start-maximized");
        options.addArguments("--disable-infobars");
        options.addArguments("--no-sandbox");
        options.addArguments("--disable-dev-shm-usage");
        // options.addArguments("--headless=new");

        driver = new ChromeDriver(options);
        wait = new WebDriverWait(driver, Duration.ofSeconds(20));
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

    private boolean restartBrowser() {
        log.warn("🔄 Перезапуск браузера...");
        quitBrowser();
        try {
            startBrowser();
            log.info("✅ Браузер перезапущен");
            return true;
        } catch (Exception e) {
            log.error("❌ Не удалось перезапустить браузер", e);
            return false;
        }
    }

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
            List<AnswerCheckedDto> results = new ArrayList<>();
            for (AnswerCheckDto dto : answerCheckDtos) {
                AnswerCheckedDto result = checkWithRetry(dto);
                results.add(result);
                log.info("✓ FIPI: {} -> {}", dto.getExternalId(), result.isRight() ? "ВЕРНО" : "НЕВЕРНО");
                sleep(DELAY_MS);
            }
            return results;
        } finally {
            lock.unlock();
        }
    }

    private AnswerCheckedDto checkWithRetry(AnswerCheckDto dto) {
        int maxAttempts = 2;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                if (!isBrowserAlive()) {
                    log.warn("⚠️ Браузер мёртв, перезапуск (попытка {}/{})", attempt, maxAttempts);
                    if (!restartBrowser()) break;
                }

                boolean ok = doCheck(dto.getExternalId(), dto.getAnswer());
                return AnswerCheckedDto.builder()
                        .externalId(dto.getExternalId())
                        .answer(dto.getAnswer())
                        .right(ok)
                        .build();

            } catch (WebDriverException e) {
                log.error("❌ WebDriver упал на {} (попытка {}/{}): {}",
                        dto.getExternalId(), attempt, maxAttempts, e.getMessage());
                if (attempt < maxAttempts && !restartBrowser()) break;

            } catch (Exception e) {
                log.error("❌ Ошибка проверки {} (попытка {}/{}): {}",
                        dto.getExternalId(), attempt, maxAttempts, e.getMessage());
                if (attempt >= maxAttempts) break;
            }
        }

        return AnswerCheckedDto.builder()
                .externalId(dto.getExternalId())
                .answer(dto.getAnswer())
                .right(false)
                .build();
    }

    // ─────────────────────────────────────────────
    //  Selenium логика
    // ─────────────────────────────────────────────

    private boolean doCheck(String externalId, String rawAnswer) {
        JavascriptExecutor js = (JavascriptExecutor) driver;

        // ── 1. Открываем страницу ──
        driver.switchTo().defaultContent();
        driver.get(FIPI_URL);

        // ── 2. Разворачиваем фильтры ──
        try {
            js.executeScript("if (typeof toggleFilters === 'function') toggleFilters();");
        } catch (Exception ignored) {}
        sleep(300);

        // ── 3. Сабмитим filters_request с qid ──
        wait.until(ExpectedConditions.presenceOfElementLocated(By.id("filters_request")));
        js.executeScript(
                "var requestForm = document.getElementById('filters_request');" +
                        "var qidField = requestForm.querySelector('input[name=\"qid\"]');" +
                        "if (!qidField) {" +
                        "  qidField = document.createElement('input');" +
                        "  qidField.type = 'hidden';" +
                        "  qidField.name = 'qid';" +
                        "  requestForm.appendChild(qidField);" +
                        "}" +
                        "qidField.value = arguments[0];" +
                        "requestForm.submit();",
                externalId
        );
        log.info("🚀 Отправили запрос с qid={}", externalId);
        sleep(2000);

        // ── 4. Переходим в iframe ──
        wait.until(ExpectedConditions.frameToBeAvailableAndSwitchToIt(
                By.id("questions_container")
        ));

        // ── 5. Ждём блок задания ──
        String blockId = "q" + externalId;
        String resultBlockId = "i" + externalId;
        String formId = "checkform" + externalId;

        try {
            wait.until(ExpectedConditions.presenceOfElementLocated(By.id(blockId)));
            log.info("✅ Загружено задание #{}", blockId);
        } catch (TimeoutException e) {
            log.error("❌ Задание {} не загрузилось", externalId);
            return false;
        }

        // ── 6. Находим форму ──
        WebElement answerForm;
        try {
            answerForm = driver.findElement(By.id(formId));
        } catch (NoSuchElementException e) {
            log.error("❌ Форма {} не найдена", formId);
            return false;
        }

        // ── 7. Определяем тип задания ──
        TaskType taskType = detectTaskType(answerForm);
        log.info("🔎 Тип задания {}: {}", externalId, taskType);

        // ── 8. Отправляем ответ в зависимости от типа ──
        switch (taskType) {
            case TEXT:
                if (!fillTextAnswer(answerForm, rawAnswer)) return false;
                break;

            case MULTI_CHOICE:
                if (!clickVariants(externalId, rawAnswer)) return false;
                break;

            case UNKNOWN:
            default:
                log.error("❌ Неизвестный тип задания {}", externalId);
                return false;
        }

        // ── 9. Старый статус ──
        By statusLocator = By.cssSelector("#" + resultBlockId + " .task-status");
        String oldStatus = "";
        try {
            oldStatus = driver.findElement(statusLocator).getText().trim().toUpperCase();
            log.info("📋 Старый статус: '{}'", oldStatus);
        } catch (NoSuchElementException ignored) {}
        final String oldStatusFinal = oldStatus;

        // ── 10. Клик "Ответить" ──
        By buttonLocator = By.cssSelector("#" + resultBlockId + " .answer-button");
        WebElement answerButton;
        try {
            answerButton = wait.until(ExpectedConditions.elementToBeClickable(buttonLocator));
        } catch (TimeoutException e) {
            log.error("❌ Кнопка 'Ответить' не найдена для {}", externalId);
            return false;
        }
        js.executeScript("arguments[0].click();", answerButton);
        log.info("🖱️ Кликнули 'Ответить'");

        // ── 11. Ждём финального статуса ──
        try {
            new WebDriverWait(driver, Duration.ofSeconds(10)).until(drv -> {
                try {
                    String txt = drv.findElement(statusLocator).getText().trim().toUpperCase();
                    return (txt.contains("ВЕРНО") || txt.contains("НЕВЕРНО"))
                            && !txt.equals(oldStatusFinal);
                } catch (StaleElementReferenceException | NoSuchElementException e) {
                    return false;
                }
            });
        } catch (TimeoutException e) {
            log.warn("⏱️ Таймаут ожидания статуса для {}", externalId);
        }

        // ── 12. Читаем результат ──
        String newStatus;
        try {
            newStatus = driver.findElement(statusLocator).getText().trim().toUpperCase();
        } catch (NoSuchElementException e) {
            log.error("❌ Финальный статус не прочитан для {}", externalId);
            return false;
        }
        log.info("🔍 Финальный статус для {}: '{}'", externalId, newStatus);

        if (newStatus.contains("НЕВЕРНО")) return false;
        if (newStatus.contains("ВЕРНО"))   return true;

        log.warn("⚠️ Неоднозначный статус '{}' для {}", newStatus, externalId);
        return false;
    }

    // ─────────────────────────────────────────────
    //  Определение типа задания и ввод ответа
    // ─────────────────────────────────────────────

    private enum TaskType {
        TEXT,         // есть видимое input[name='answer']
        MULTI_CHOICE, // только hidden input + есть selectVariant{ID}
        UNKNOWN
    }

    /**
     * Определяет тип задания по содержимому формы.
     */
    private TaskType detectTaskType(WebElement answerForm) {
        // Ищем видимое поле для ввода
        for (WebElement el : answerForm.findElements(By.cssSelector("input[name='answer']"))) {
            String type = el.getAttribute("type");
            if (!"hidden".equalsIgnoreCase(type) && el.isDisplayed()) {
                return TaskType.TEXT;
            }
        }

        // Видимого нет — проверяем есть ли кликабельные варианты
        // Признак — наличие td с onclick="selectVariant..."
        List<WebElement> variants = answerForm.findElements(
                By.cssSelector("td[onclick^='selectVariant']")
        );
        if (!variants.isEmpty()) {
            return TaskType.MULTI_CHOICE;
        }

        // Есть только hidden input — тоже считаем мульти-выбор (на всякий случай)
        for (WebElement el : answerForm.findElements(By.cssSelector("input[name='answer']"))) {
            if ("hidden".equalsIgnoreCase(el.getAttribute("type"))) {
                return TaskType.MULTI_CHOICE;
            }
        }

        return TaskType.UNKNOWN;
    }

    /**
     * Заполняет текстовое поле ответа.
     */
    private boolean fillTextAnswer(WebElement answerForm, String rawAnswer) {
        JavascriptExecutor js = (JavascriptExecutor) driver;

        WebElement input = null;
        for (WebElement el : answerForm.findElements(By.cssSelector("input[name='answer']"))) {
            String type = el.getAttribute("type");
            if (!"hidden".equalsIgnoreCase(type)) {
                input = el;
                break;
            }
        }
        if (input == null) {
            log.error("❌ Видимое поле ответа не найдено");
            return false;
        }

        String answer = rawAnswer == null ? "" : rawAnswer.trim().toLowerCase().replaceAll("\\s+", "");
        log.info("✏️ Текстовый ответ: '{}'", answer);

        js.executeScript(
                "arguments[0].value = arguments[1];" +
                        "arguments[0].dispatchEvent(new Event('input', {bubbles: true}));" +
                        "arguments[0].dispatchEvent(new Event('change', {bubbles: true}));",
                input, answer
        );
        return true;
    }

    /**
     * Кликает по вариантам через selectVariant{externalId}(N).
     * Ответ "124" / "1,2,4" / "1 2 4" — варианты 1, 2, 4.
     */
    /**
     * Кликает по вариантам через selectVariant{externalId}(N).
     * Ответ "124" / "1,2,4" / "1 2 4" — варианты 1, 2, 4.
     * ВАЖНО: selectVariant() принимает индекс с 0, поэтому отнимаем 1.
     */
    private boolean clickVariants(String externalId, String rawAnswer) {
        JavascriptExecutor js = (JavascriptExecutor) driver;

        String digits = rawAnswer == null ? "" : rawAnswer.replaceAll("[^0-9]", "");
        if (digits.isEmpty()) {
            log.error("❌ Не удалось распарсить варианты из '{}'", rawAnswer);
            return false;
        }

        log.info("☑️ Клик по вариантам: {}", digits.chars()
                .mapToObj(c -> String.valueOf((char) c))
                .reduce((a, b) -> a + "," + b)
                .orElse(""));

        Boolean ok = (Boolean) js.executeScript(
                "var fnName = 'selectVariant' + arguments[0];" +
                        "var fn = window[fnName];" +
                        "if (typeof fn !== 'function') {" +
                        "  console.warn('Функция ' + fnName + ' не найдена');" +
                        "  return false;" +
                        "}" +
                        "var digits = arguments[1];" +
                        "for (var i = 0; i < digits.length; i++) {" +
                        "  var num = parseInt(digits[i]) - 1;" +    // ← -1: индексация с 0
                        "  if (!isNaN(num) && num >= 0) fn(num);" +
                        "}" +
                        "return true;",
                externalId, digits
        );

        if (Boolean.FALSE.equals(ok)) {
            log.error("❌ Функция selectVariant{} не найдена", externalId);
            return false;
        }

        try {
            String currentValue = (String) js.executeScript(
                    "var form = document.getElementById('checkform" + externalId + "');" +
                            "var inp = form.querySelector('input[name=\"answer\"]');" +
                            "return inp ? inp.value : 'null';"
            );
            log.info("📊 Hidden input value после кликов: '{}'", currentValue);
        } catch (Exception ignored) {}

        return true;
    }

    private void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}