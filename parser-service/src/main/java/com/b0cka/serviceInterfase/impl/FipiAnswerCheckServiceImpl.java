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

@Service
@Slf4j
public class FipiAnswerCheckServiceImpl implements FipiAnswerCheckService {

    private static final String FIPI_URL =
            "https://ege.fipi.ru/bank/index.php?proj=AF0ED3F2557F8FFC4C06F80B6803FD26";

    private WebDriver driver;
    private WebDriverWait wait;

    @PostConstruct
    public void init() {
        WebDriverManager.chromedriver().setup();
        startBrowser();
        log.info("✅ ChromeDriver запущен");
    }

    @PreDestroy
    public void destroy() {
        if (driver != null) {
            try { driver.quit(); } catch (Exception ignored) {}
        }
    }

    private void startBrowser() {
        ChromeOptions options = new ChromeOptions();
        options.addArguments("--disable-blink-features=AutomationControlled");
        options.addArguments("--start-maximized");
        // options.addArguments("--headless=new"); // для сервера
        driver = new ChromeDriver(options);
        wait = new WebDriverWait(driver, Duration.ofSeconds(20));
    }

    @Override
    public List<AnswerCheckedDto> check(List<AnswerCheckDto> answerCheckDtos) {
        if (answerCheckDtos == null || answerCheckDtos.isEmpty()) return List.of();

        List<AnswerCheckedDto> results = new ArrayList<>();
        for (AnswerCheckDto dto : answerCheckDtos) {
            boolean ok = findTask(dto.getExternalId());
            results.add(AnswerCheckedDto.builder()
                    .externalId(dto.getExternalId())
                    .answer(dto.getAnswer())
                    .right(ok)
                    .build());
            sleep(500);
        }
        return results;
    }

    /**
     * ШАГ 1: Просто найти задание по ID и убедиться что оно появилось в iframe.
     * Пока что НЕ отвечаем — только ищем и оставляем браузер на странице.
     */
    private boolean findTask(String externalId) {
        try {
            JavascriptExecutor js = (JavascriptExecutor) driver;

            driver.switchTo().defaultContent();
            driver.get(FIPI_URL);
            log.info("🌐 Открыли страницу для поиска {}", externalId);

            // Разворачиваем фильтры (на всякий случай)
            try {
                js.executeScript("if (typeof toggleFilters === 'function') toggleFilters();");
            } catch (Exception ignored) {}
            sleep(500);

            // Ждём что form filters_request существует
            wait.until(ExpectedConditions.presenceOfElementLocated(By.id("filters_request")));
            log.info("✅ Форма filters_request найдена");

            // 🔥 Вручную добавляем qid и сабмитим форму filters_request
            log.info("🚀 Отправляем форму filters_request с qid={}", externalId);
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

            // Ждём перезагрузки iframe
            sleep(2500);

            // Переключаемся в iframe
            wait.until(ExpectedConditions.frameToBeAvailableAndSwitchToIt(
                    By.id("questions_container")
            ));
            log.info("📦 Переключились в iframe");

            // Ищем НАШ блок
            String blockId = "q" + externalId;
            try {
                wait.until(ExpectedConditions.presenceOfElementLocated(By.id(blockId)));
                log.info("✅✅✅ НАЙДЕН блок задания #{}!", blockId);

                String info = (String) js.executeScript(
                        "var blocks = document.querySelectorAll('div[id^=\"q\"]');" +
                                "var ids = []; blocks.forEach(b => ids.push(b.id));" +
                                "return 'Всего ' + blocks.length + ' заданий: ' + ids.join(', ');"
                );
                log.info("ℹ️ {}", info);
                return true;

            } catch (TimeoutException e) {
                String info = (String) js.executeScript(
                        "var blocks = document.querySelectorAll('div[id^=\"q\"]');" +
                                "var ids = []; blocks.forEach(b => ids.push(b.id));" +
                                "return 'Всего ' + blocks.length + ' заданий: ' + ids.join(', ');"
                );
                log.error("❌ Блок #{} НЕ найден! {}", blockId, info);
                return false;
            }

        } catch (Exception e) {
            log.error("❌ Ошибка при поиске {}: {}", externalId, e.getMessage());
            return false;
        }
    }

    private void sleep(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
}