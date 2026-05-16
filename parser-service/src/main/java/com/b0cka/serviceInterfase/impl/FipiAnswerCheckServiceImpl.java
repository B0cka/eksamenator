package com.b0cka.serviceInterfase.impl;

import com.b0cka.dto.AnswerCheckDto;
import com.b0cka.dto.AnswerCheckedDto;
import com.b0cka.serviceInterfase.FipiAnswerCheckService;
import io.github.bonigarcia.wdm.WebDriverManager;
import jakarta.annotation.PostConstruct;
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

@Service
@Slf4j
public class FipiAnswerCheckServiceImpl implements FipiAnswerCheckService {

    private static final String FIPI_URL =
            "https://ege.fipi.ru/bank/index.php?proj=AF0ED3F2557F8FFC4C06F80B6803FD26";
    private static final long DELAY_MS = 1500;

    // 🔥 Драйвер скачивается ОДИН раз при старте приложения
    @PostConstruct
    public void init() {
        WebDriverManager.chromedriver().setup();
        log.info("✅ ChromeDriver pre-initialized");
    }

    @Override
    public List<AnswerCheckedDto> check(List<AnswerCheckDto> answerCheckDtos) {
        if (answerCheckDtos == null || answerCheckDtos.isEmpty()) return List.of();

        List<AnswerCheckedDto> results = new ArrayList<>();
        for (AnswerCheckDto dto : answerCheckDtos) {
            try {
                boolean ok = checkSingle(dto.getExternalId(), dto.getAnswer());
                results.add(AnswerCheckedDto.builder()
                        .externalId(dto.getExternalId())
                        .answer(dto.getAnswer())
                        .right(ok).build());
                log.info("✓ FIPI: {} -> {}", dto.getExternalId(), ok ? "ВЕРНО" : "НЕВЕРНО");
            } catch (Exception e) {
                log.error("✗ Check failed for {}", dto.getExternalId(), e);
                results.add(AnswerCheckedDto.builder()
                        .externalId(dto.getExternalId())
                        .answer(dto.getAnswer())
                        .right(false).build());
            }
            try { Thread.sleep(DELAY_MS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }
        return results;
    }

    // 🔥 Изолированный браузер на каждую задачу = 100% стабильность
    private boolean checkSingle(String externalId, String rawAnswer) {
        ChromeOptions options = new ChromeOptions();
        options.addArguments("--disable-blink-features=AutomationControlled");
        options.addArguments("--start-maximized");
        // options.addArguments("--headless"); // раскомментируй для сервера

        WebDriver driver = new ChromeDriver(options);
        WebDriverWait wait = new WebDriverWait(driver, Duration.ofSeconds(15));

        try {
            return doCheck(driver, wait, externalId, rawAnswer);
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        } finally {
            driver.quit(); // гарантированная очистка
        }
    }

    // 📋 Твоя оригинальная логика (без изменений)
    private boolean doCheck(WebDriver driver, WebDriverWait wait, String externalId, String rawAnswer)
            throws InterruptedException {

        String answerToSend = normalizeAnswer(rawAnswer);
        driver.get(FIPI_URL);
        driver.switchTo().defaultContent();

        WebElement qidInput;
        try {
            qidInput = driver.findElement(By.name("qid"));
        } catch (NoSuchElementException e) {
            qidInput = null;
        }

        if (qidInput == null || !qidInput.isDisplayed() || !qidInput.isEnabled()) {
            WebElement toggle = driver.findElement(
                    By.cssSelector("span.filter-button-img-link, i.filter-button-arrow"));
            ((JavascriptExecutor) driver).executeScript("arguments[0].click();", toggle);
            Thread.sleep(300);
            qidInput = wait.until(ExpectedConditions.presenceOfElementLocated(By.name("qid")));
        }

        JavascriptExecutor js = (JavascriptExecutor) driver;
        js.executeScript("arguments[0].focus(); arguments[0].value = arguments[1];", qidInput, externalId);
        js.executeScript("arguments[0].click();", driver.findElement(By.cssSelector("div.filter-button.button-find")));

        wait.until(ExpectedConditions.frameToBeAvailableAndSwitchToIt(By.id("questions_container")));

        WebElement answerInput = null;
        try {
            WebElement candidate = driver.findElement(By.cssSelector("input[name='answer']"));
            String type = candidate.getAttribute("type");
            if (candidate.isDisplayed() && (type == null || !type.equalsIgnoreCase("hidden"))) {
                answerInput = candidate;
            }
        } catch (NoSuchElementException ignored) {}

        if (answerInput != null) {
            js.executeScript("arguments[0].focus(); arguments[0].value = arguments[1];", answerInput, answerToSend);
        } else {
            try {
                answerInput = driver.findElement(By.cssSelector("input[type='hidden'][name='answer']"));
            } catch (NoSuchElementException e) {
                return false;
            }
            js.executeScript("arguments[0].value = arguments[1];", answerInput, answerToSend);
        }

        WebElement statusSpanBefore = wait.until(
                ExpectedConditions.presenceOfElementLocated(By.cssSelector("span.task-status")));
        String oldStatus = statusSpanBefore.getText().trim();

        WebElement answerButton = wait.until(
                ExpectedConditions.elementToBeClickable(By.cssSelector("span.answer-button")));
        js.executeScript("arguments[0].click();", answerButton);

        WebElement statusSpanAfter = wait.until(
                ExpectedConditions.presenceOfElementLocated(By.cssSelector("span.task-status")));
        new WebDriverWait(driver, Duration.ofSeconds(10)).until(drv -> {
            try {
                String txt = statusSpanAfter.getText().trim();
                return !txt.isEmpty() && !txt.equals(oldStatus);
            } catch (StaleElementReferenceException e) {
                return false;
            }
        });

        String newStatus = statusSpanAfter.getText().trim().toUpperCase();
        if (newStatus.contains("НЕВЕРНО")) return false;
        if (newStatus.contains("ВЕРНО"))   return true;
        if (newStatus.contains("РЕШЕНО"))  return true;
        return false;
    }

    private static String normalizeAnswer(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        String digits = s.replaceAll("[^0-9]", "");
        return digits.isEmpty() ? s : digits;
    }
}