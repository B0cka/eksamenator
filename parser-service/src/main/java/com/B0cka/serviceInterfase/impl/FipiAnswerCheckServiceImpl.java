package com.B0cka.serviceInterfase.impl;

import com.B0cka.common.dto.AnswerCheckDto;
import com.B0cka.common.dto.AnswerCheckedDto;
import com.B0cka.config.FipiParserProperties;
import com.B0cka.serviceInterfase.FipiAnswerCheckService;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.openqa.selenium.*;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;

@Service
@Slf4j
@RequiredArgsConstructor
public class FipiAnswerCheckServiceImpl implements FipiAnswerCheckService {

    private final FipiParserProperties fipiParserProperties;

    private static final long DELAY_MS = 500;

    private final FirefoxDriverFactory driverFactory;

    private WebDriver driver;
    private WebDriverWait wait;

    private final ReentrantLock lock = new ReentrantLock();

    // ─────────────────────────────────────────────
    //  Жизненный цикл браузера
    // ─────────────────────────────────────────────

    @PostConstruct
    public void init() {
        startBrowser();
        log.info("✅ FirefoxDriver запущен");
    }

    @PreDestroy
    public void destroy() {
        quitBrowser();
        log.info("🛑 FirefoxDriver остановлен");
    }

    private void startBrowser() {
        driver = driverFactory.create();
        wait = new WebDriverWait(driver, Duration.ofSeconds(30));
        log.info("🌐 Firefox запущен");
        
        // Переходим на страницу сразу после запуска для инициализации
        String mathUrl = fipiParserProperties.getLinks().get("math");
        if (mathUrl != null && !mathUrl.isEmpty()) {
            try {
                driver.get(mathUrl);
                sleep(2000);
                log.info("📄 Страница математики загружена для инициализации");
            } catch (Exception e) {
                log.warn("⚠️ Не удалось загрузить страницу при инициализации: {}", e.getMessage());
            }
        }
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
            
            // После перезапуска также загружаем страницу
            String mathUrl = fipiParserProperties.getLinks().get("math");
            if (mathUrl != null && !mathUrl.isEmpty()) {
                try {
                    driver.get(mathUrl);
                    sleep(2000);
                    log.info("📄 Страница математики загружена после перезапуска");
                } catch (Exception e) {
                    log.warn("⚠️ Не удалось загрузить страницу после перезапуска: {}", e.getMessage());
                }
            }
            
            return true;
        } catch (Exception e) {
            log.error("❌ Не удалось перезапустить браузер", e);
            return false;
        }
    }

    private boolean isBrowserAlive() {
        try {
            if (driver == null) {
                return false;
            }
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
    public List<AnswerCheckedDto> check(List<AnswerCheckDto> answerCheckDtos, String subject) {
        if (answerCheckDtos == null || answerCheckDtos.isEmpty()) {
            return List.of();
        }

        lock.lock();
        try {
            List<AnswerCheckedDto> results = new ArrayList<>();

            for (AnswerCheckDto dto : answerCheckDtos) {
                AnswerCheckedDto result = checkWithRetry(dto, subject);
                results.add(result);

                log.info(
                        "✓ FIPI: {} -> {}",
                        dto.getExternalId(),
                        result.isRight() ? "ВЕРНО" : "НЕВЕРНО"
                );

                sleep(DELAY_MS);
            }

            return results;
        } finally {
            lock.unlock();
        }
    }

    private AnswerCheckedDto checkWithRetry(AnswerCheckDto dto, String subject) {
        int maxAttempts = 2;

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                if (!isBrowserAlive()) {
                    log.warn("⚠️ Браузер мёртв, перезапуск (попытка {}/{})", attempt, maxAttempts);
                    if (!restartBrowser()) {
                        break;
                    }
                }

                String fipiUrl = fipiParserProperties.getLinks().get(subject);

                boolean ok = doCheck(dto.getExternalId(), dto.getAnswer(), fipiUrl);

                return AnswerCheckedDto.builder()
                        .externalId(dto.getExternalId())
                        .answer(dto.getAnswer())
                        .right(ok)
                        .build();

            } catch (WebDriverException e) {
                log.error(
                        "❌ WebDriver упал на {} (попытка {}/{}): {}",
                        dto.getExternalId(),
                        attempt,
                        maxAttempts,
                        e.getMessage()
                );

                if (attempt < maxAttempts && !restartBrowser()) {
                    break;
                }
            } catch (Exception e) {
                log.error(
                        "❌ Ошибка проверки {} (попытка {}/{}): {}",
                        dto.getExternalId(),
                        attempt,
                        maxAttempts,
                        e.getMessage()
                );

                if (attempt >= maxAttempts) {
                    break;
                }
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

    private boolean doCheck(String externalId, String rawAnswer, String fipiUrl) {
        JavascriptExecutor js = (JavascriptExecutor) driver;

        // ── 1. Открываем страницу ──
        driver.switchTo().defaultContent();
        
        // Всегда переходим на нужную страницу для предмета
        String currentUrl = driver.getCurrentUrl();
        boolean needNavigate = true;
        
        if (currentUrl != null && currentUrl.contains("proj=")) {
            // Извлекаем proj из текущего URL и сравниваем
            if (fipiUrl != null && !fipiUrl.isEmpty()) {
                String currentProj = extractProj(currentUrl);
                String targetProj = extractProj(fipiUrl);
                if (currentProj != null && currentProj.equals(targetProj)) {
                    needNavigate = false;
                }
            }
        }
        
        if (needNavigate) {
            log.info("📄 Переходим на страницу: {}", fipiUrl);
            driver.get(fipiUrl);
            sleep(2500);
        } else {
            log.info("📄 Уже на правильной странице, обновляем для чистоты состояния");
            driver.navigate().refresh();
            sleep(2000);
        }

        // ── 2. Разворачиваем фильтры ──
        try {
            wait.until(ExpectedConditions.presenceOfElementLocated(By.id("filters_request")));
            js.executeScript("if (typeof toggleFilters === 'function') toggleFilters();");
        } catch (Exception e) {
            log.warn("⚠️ Не удалось развернуть фильтры: {}", e.getMessage());
        }

        sleep(500);

        // ── 3. Сабмитим filters_request с qid ──
        WebElement filtersForm;
        try {
            filtersForm = wait.until(ExpectedConditions.presenceOfElementLocated(By.id("filters_request")));
        } catch (TimeoutException e) {
            log.error("❌ Форма filters_request не найдена, возможно страница не загрузилась");
            return false;
        }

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

        sleep(2500);

        // ── 4. Переходим в iframe ──
        try {
            wait.until(ExpectedConditions.frameToBeAvailableAndSwitchToIt(
                    By.id("questions_container")
            ));
            log.info("✅ Переключились в iframe questions_container");
        } catch (TimeoutException e) {
            log.error("❌ iframe questions_container не найден");
            return false;
        }

        // ── 5. Ждём блок задания ──
        String blockId = "q" + externalId;
        String resultBlockId = "i" + externalId;
        String formId = "checkform" + externalId;

        try {
            // Увеличиваем таймаут ожидания задания
            new WebDriverWait(driver, Duration.ofSeconds(20))
                    .until(ExpectedConditions.presenceOfElementLocated(By.id(blockId)));
            log.info("✅ Загружено задание #{}", blockId);
        } catch (TimeoutException e) {
            log.error("❌ Задание {} не загрузилось за 20 секунд", externalId);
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

        // ── 7. Дебаг формы ──
        try {
            String formDebug = (String) js.executeScript(
                    "var f = document.getElementById(arguments[0]);" +
                            "if (!f) return 'FORM NOT FOUND';" +
                            "var inputs = f.querySelectorAll('input, select, textarea');" +
                            "var info = [];" +
                            "info.push('Полей: ' + inputs.length);" +
                            "inputs.forEach(function(el) {" +
                            "  info.push('  ' + el.tagName + ' name=' + el.name + ' type=' + (el.type||'-') + ' value=' + el.value);" +
                            "});" +
                            "var clickables = f.querySelectorAll('[onclick*=\"selectVariant\"]');" +
                            "info.push('selectVariant clickables: ' + clickables.length);" +
                            "return info.join('\\n');",
                    formId
            );

            log.info("🔍 Дебаг формы {}:\n{}", formId, formDebug);
        } catch (Exception e) {
            log.warn("⚠️ Не удалось получить дебаг формы: {}", e.getMessage());
        }

        // ── 8. Определяем тип задания ──
        boolean hasVisibleInput = false;
        WebElement visibleInput = null;

        for (WebElement el : answerForm.findElements(By.cssSelector("input[name='answer']"))) {
            String type = el.getAttribute("type");

            if (!"hidden".equalsIgnoreCase(type) && el.isDisplayed()) {
                hasVisibleInput = true;
                visibleInput = el;
                break;
            }
        }

        boolean hasSelects = !answerForm
                .findElements(By.cssSelector("select[name^='ans']"))
                .isEmpty();

        boolean hasVariants = !answerForm
                .findElements(By.cssSelector("[onclick*='selectVariant']"))
                .isEmpty();

        String answerToSend = prepareAnswer(rawAnswer);

        log.info("✏️ Ответ '{}' → '{}'", rawAnswer, answerToSend);

        // ── 9. Отправляем ответ ──
        if (hasVisibleInput) {
            log.info("📝 Тип: ТЕКСТОВЫЙ");

            js.executeScript(
                    "arguments[0].value = arguments[1];" +
                            "arguments[0].dispatchEvent(new Event('input', {bubbles: true}));" +
                            "arguments[0].dispatchEvent(new Event('change', {bubbles: true}));",
                    visibleInput,
                    answerToSend
            );

        } else if (hasSelects) {
            log.info("🎯 Тип: СООТВЕТСТВИЕ (selects)");

            Boolean ok = (Boolean) js.executeScript(
                    "var form = document.getElementById(arguments[0]);" +
                            "if (!form) return false;" +
                            "var digits = arguments[1];" +
                            "var selects = form.querySelectorAll('select[name^=\"ans\"]');" +
                            "if (selects.length === 0) return false;" +
                            "for (var i = 0; i < selects.length && i < digits.length; i++) {" +
                            "  selects[i].value = digits[i];" +
                            "  selects[i].dispatchEvent(new Event('change', {bubbles: true}));" +
                            "}" +
                            "return true;",
                    formId,
                    answerToSend
            );

            if (Boolean.FALSE.equals(ok)) {
                log.error("❌ Не удалось установить значения в select для {}", externalId);
                return false;
            }

            String hiddenValue = (String) js.executeScript(
                    "var form = document.getElementById(arguments[0]);" +
                            "var inp = form.querySelector('input[name=\"answer\"]');" +
                            "return inp ? inp.value : 'null';",
                    formId
            );

            log.info("📊 Hidden value после select: '{}'", hiddenValue);

        } else if (hasVariants) {
            log.info("☑️ Тип: МНОЖЕСТВЕННЫЙ ВЫБОР (selectVariant)");

            if (!clickVariants(externalId, rawAnswer)) {
                return false;
            }

        } else {
            log.info("🔒 Тип: HIDDEN (запись напрямую)");

            Boolean ok = (Boolean) js.executeScript(
                    "var form = document.getElementById(arguments[0]);" +
                            "if (!form) return false;" +
                            "var inp = form.querySelector('input[name=\"answer\"]');" +
                            "if (!inp) return false;" +
                            "inp.value = arguments[1];" +
                            "inp.dispatchEvent(new Event('change', {bubbles: true}));" +
                            "return true;",
                    formId,
                    answerToSend
            );

            if (Boolean.FALSE.equals(ok)) {
                log.error("❌ Не удалось записать в hidden для {}", externalId);
                return false;
            }

            String written = (String) js.executeScript(
                    "var f = document.getElementById(arguments[0]);" +
                            "var inp = f.querySelector('input[name=\"answer\"]');" +
                            "return inp ? inp.value : 'null';",
                    formId
            );

            log.info("📊 Записано в hidden: '{}'", written);
        }

        // ── 10. Старый статус ──
        By resultBlockLocator = By.id(resultBlockId);
        By statusLocator = By.cssSelector(".task-status");

        String oldStatus = "";

        try {
            oldStatus = driver.findElement(resultBlockLocator)
                    .findElement(statusLocator)
                    .getText()
                    .trim()
                    .toUpperCase();

            log.info("📋 Старый статус: '{}'", oldStatus);
        } catch (NoSuchElementException ignored) {
        }

        final String oldStatusFinal = oldStatus;

        // ── 11. Клик "Ответить" ──
        WebElement answerButton;

        try {
            answerButton = wait.until(drv -> {
                try {
                    WebElement block = drv.findElement(resultBlockLocator);
                    WebElement btn = block.findElement(By.cssSelector(".answer-button"));

                    if (btn.isDisplayed() && btn.isEnabled()) {
                        return btn;
                    }

                    return null;
                } catch (StaleElementReferenceException | NoSuchElementException e) {
                    return null;
                }
            });
        } catch (TimeoutException e) {
            log.error("❌ Кнопка 'Ответить' не найдена для {}", externalId);
            return false;
        }

        js.executeScript("arguments[0].click();", answerButton);

        log.info("🖱️ Кликнули 'Ответить'");

        // ── 12. Ждём финального статуса ──
        try {
            new WebDriverWait(driver, Duration.ofSeconds(10)).until(drv -> {
                try {
                    WebElement block = drv.findElement(resultBlockLocator);
                    String txt = block.findElement(statusLocator)
                            .getText()
                            .trim()
                            .toUpperCase();

                    return (txt.contains("ВЕРНО") || txt.contains("НЕВЕРНО"))
                            && !txt.equals(oldStatusFinal);
                } catch (StaleElementReferenceException | NoSuchElementException e) {
                    return false;
                }
            });
        } catch (TimeoutException e) {
            log.warn("⏱️ Таймаут ожидания статуса для {}", externalId);
        }

        // ── 13. Читаем результат ──
        String newStatus;

        try {
            newStatus = driver.findElement(resultBlockLocator)
                    .findElement(statusLocator)
                    .getText()
                    .trim()
                    .toUpperCase();
        } catch (NoSuchElementException e) {
            log.error("❌ Финальный статус не прочитан для {}", externalId);
            return false;
        }

        log.info("🔍 Финальный статус для {}: '{}'", externalId, newStatus);

        if (newStatus.contains("НЕВЕРНО")) {
            return false;
        }

        if (newStatus.contains("ВЕРНО")) {
            return true;
        }

        log.warn("⚠️ Неоднозначный статус '{}' для {}", newStatus, externalId);
        return false;
    }

    /**
     * Извлекает значение proj из URL
     */
    private String extractProj(String url) {
        if (url == null || url.isEmpty()) {
            return null;
        }
        try {
            int projIndex = url.indexOf("proj=");
            if (projIndex == -1) {
                return null;
            }
            String afterProj = url.substring(projIndex + 5);
            int endIndex = afterProj.indexOf('&');
            if (endIndex == -1) {
                return afterProj.trim();
            }
            return afterProj.substring(0, endIndex).trim();
        } catch (Exception e) {
            log.warn("⚠️ Не удалось извлечь proj из URL: {}", e.getMessage());
            return null;
        }
    }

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

        log.info("☑️ Клик по вариантам: {}", digits);

        Boolean ok = (Boolean) js.executeScript(
                "var fnName = 'selectVariant' + arguments[0];" +
                        "var fn = window[fnName];" +
                        "if (typeof fn !== 'function') return false;" +
                        "var digits = arguments[1];" +
                        "for (var i = 0; i < digits.length; i++) {" +
                        "  var num = parseInt(digits[i]) - 1;" +
                        "  if (!isNaN(num) && num >= 0) fn(num);" +
                        "}" +
                        "return true;",
                externalId,
                digits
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

            log.info("📊 Hidden value после кликов: '{}'", currentValue);
        } catch (Exception ignored) {
        }

        return true;
    }

    /**
     * Простая нормализация: убираем пробелы, запятые, нижний регистр.
     */
    private static String prepareAnswer(String raw) {
        if (raw == null) {
            return "";
        }

        return raw.trim()
                .toLowerCase()
                .replaceAll("[\\s,]+", "");
    }

    private void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}