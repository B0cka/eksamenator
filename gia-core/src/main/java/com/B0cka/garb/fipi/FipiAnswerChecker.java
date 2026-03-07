package com.B0cka.garb.fipi;

import io.github.bonigarcia.wdm.WebDriverManager;
import org.openqa.selenium.*;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;

public class FipiAnswerChecker {

    private static final String FIPI_URL =
            "https://ege.fipi.ru/bank/index.php?proj=AF0ED3F2557F8FFC4C06F80B6803FD26";

    public static void ref(String taskId, String answer) {
        WebDriverManager.chromedriver().setup();
        ChromeOptions options = new ChromeOptions();
        options.addArguments("--disable-blink-features=AutomationControlled");
        options.addArguments("--start-maximized");

        WebDriver driver = new ChromeDriver(options);
        WebDriverWait wait = new WebDriverWait(driver, Duration.ofSeconds(15));

        try {
            boolean ok = checkAnswerOnFipi(driver, wait, taskId, answer);
            System.out.println("=== РЕЗУЛЬТАТ ===");
            System.out.println("Задание " + taskId + ", ответ \"" + answer + "\" -> " +
                    (ok ? "ВЕРНО" : "НЕВЕРНО"));

        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            driver.quit();
        }
    }

    public static boolean checkAnswerOnFipi(WebDriver driver,
                                            WebDriverWait wait,
                                            String externalId,
                                            String rawAnswer) throws InterruptedException {

        String answerToSend = normalizeAnswer(rawAnswer);

        // 1. Открываем банк
        driver.get(FIPI_URL);
        driver.switchTo().defaultContent();

        // 1.1. Поле "Номер задания" name="qid"
        WebElement qidInput;
        try {
            qidInput = driver.findElement(By.name("qid"));
        } catch (NoSuchElementException e) {
            qidInput = null;
        }

        // если панель закрыта — открываем "Подбор заданий"
        if (qidInput == null || !qidInput.isDisplayed() || !qidInput.isEnabled()) {
//            System.out.println("Панель 'Подбор заданий' закрыта, открываю...");
            WebElement toggle = driver.findElement(
                    By.cssSelector("span.filter-button-img-link, i.filter-button-arrow"));
            ((JavascriptExecutor) driver).executeScript("arguments[0].click();", toggle);
            Thread.sleep(300);
            qidInput = new WebDriverWait(driver, Duration.ofSeconds(10)).until(
                    ExpectedConditions.presenceOfElementLocated(By.name("qid"))
            );
        }

        // 1.2. Вводим номер задания через JS
        JavascriptExecutor js = (JavascriptExecutor) driver;
        js.executeScript(
                "arguments[0].focus(); arguments[0].value = arguments[1];",
                qidInput, externalId
        );
//        System.out.println("Ввел номер задания: " + externalId);

        // 1.3. Кликаем "НАЙТИ"
        WebElement findButton = driver.findElement(
                By.cssSelector("div.filter-button.button-find"));
        js.executeScript("arguments[0].click();", findButton);

        // 2. Переходим в iframe с заданиями
        wait.until(ExpectedConditions.frameToBeAvailableAndSwitchToIt(
                By.id("questions_container")));
//        System.out.println("Переключился в iframe questions_container");

        // 3. Поле ответа: сначала видимое input[name=answer], иначе скрытое
        WebElement answerInput = null;
        try {
            WebElement candidate = driver.findElement(By.cssSelector("input[name='answer']"));
            String type = candidate.getAttribute("type");
            if (candidate.isDisplayed() && (type == null || !type.equalsIgnoreCase("hidden"))) {
                answerInput = candidate;
            }
        } catch (NoSuchElementException ignored) {}

        if (answerInput != null) {
            js.executeScript(
                    "arguments[0].focus(); arguments[0].value = arguments[1];",
                    answerInput, answerToSend
            );
            System.out.println("Ввел ответ в видимый input[name='answer']: " + answerToSend);
        } else {
            // пробуем скрытый
            try {
                answerInput = driver.findElement(
                        By.cssSelector("input[type='hidden'][name='answer']"));
            } catch (NoSuchElementException e) {
                System.err.println("Не нашёл ни видимого, ни скрытого input[name='answer']");
                return false;
            }
            js.executeScript(
                    "arguments[0].value = arguments[1];",
                    answerInput, answerToSend
            );
            System.out.println("Записал ответ в скрытый input[name='answer']: " + answerToSend);
        }

        // 4. Статус до ответа
        WebElement statusSpanBefore = wait.until(
                ExpectedConditions.presenceOfElementLocated(
                        By.cssSelector("span.task-status"))
        );
        String oldStatus = statusSpanBefore.getText().trim();
//        System.out.println("Исходный статус: " + oldStatus);

        // 5. Кнопка "Ответить" (первая на странице внутри iframe)
        WebElement answerButton = wait.until(
                ExpectedConditions.elementToBeClickable(
                        By.cssSelector("span.answer-button"))
        );
        js.executeScript("arguments[0].click();", answerButton);
//        System.out.println("Нажал кнопку 'Ответить'");

        // 6. Ждём изменения статуса
        WebElement statusSpanAfter = wait.until(
                ExpectedConditions.presenceOfElementLocated(
                        By.cssSelector("span.task-status"))
        );

        WebDriverWait statusWait = new WebDriverWait(driver, Duration.ofSeconds(10));
        statusWait.until(drv -> {
            try {
                String txt = statusSpanAfter.getText().trim();
                return !txt.isEmpty() && !txt.equals(oldStatus);
            } catch (StaleElementReferenceException e) {
                return false;
            }
        });

        String newStatus = statusSpanAfter.getText().trim().toUpperCase();
//        System.out.println("Новый статус: " + newStatus);

        // Интерпретация:
        // ФИПИ пишет в статусе: "НЕ РЕШЕНО" / "ВЕРНО" / "НЕВЕРНО" (и т.п.)
        // Нам нужно ТОЛЬКО "ВЕРНО".
        if (newStatus.contains("НЕВЕРНО")) return false;
        if (newStatus.contains("ВЕРНО"))   return true;

        // Если вдруг формат другой (РЕШЕНО/НЕ РЕШЕНО) — считаем РЕШЕНО как верно
        if (newStatus.contains("РЕШЕНО"))  return true;
        return false;
    }

    private static String normalizeAnswer(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        String digits = s.replaceAll("[^0-9]", "");
        if (!digits.isEmpty()) return digits;
        return s;
    }
}