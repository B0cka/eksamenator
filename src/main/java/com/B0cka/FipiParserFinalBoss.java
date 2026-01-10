package com.B0cka;

import io.github.bonigarcia.wdm.WebDriverManager;
import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;
import java.util.List;

public class FipiParserFinalBoss {

    public static void main(String[] args) {
        WebDriverManager.chromedriver().setup();

        ChromeOptions options = new ChromeOptions();
        // options.addArguments("--headless"); // Раскомментируй для работы без окна
        options.addArguments("--disable-blink-features=AutomationControlled");

        WebDriver driver = new ChromeDriver(options);

        try {
            String url = "https://ege.fipi.ru/bank/index.php?proj=AF0ED3F2557F8FFC4C06F80B6803FD26";

            System.out.println("🚀 Загружаю ФИПИ...");
            driver.get(url);

            WebDriverWait wait = new WebDriverWait(driver, Duration.ofSeconds(20));
            // Ждем появления самого фрейма
            wait.until(ExpectedConditions.presenceOfElementLocated(By.id("questions_container")));

            int currentPage = 1;
            boolean hasNextPage = true;

            while (hasNextPage) {

                switchToQuestionsContext(driver, wait);

                List<WebElement> blocks = driver.findElements(By.className("qblock"));
                System.out.println("Найдено заданий: " + blocks.size());

                for (WebElement block : blocks) {
                    // ID
                    String rawId = block.getAttribute("id");
                    String cleanId = (rawId != null && rawId.startsWith("q")) ? rawId.substring(1) : rawId;

                    // Текст
                    String questionText = "[Текст не найден]";
                    try {
                        questionText = block.findElement(By.className("cell_0")).getText().trim();
                    } catch (Exception e) {}

                    // Варианты
                    String variants = null;
                    try {
                        List<WebElement> variantEls = block.findElements(By.className("varinats-block"));
                        if (!variantEls.isEmpty()) {
                            variants = variantEls.get(0).getText().trim();
                        }
                    } catch (Exception e) {}

                    // Вывод (или сохранение в List)
                    System.out.println("🆔 " + cleanId + " | 📜 " + (questionText.length() > 30 ? questionText.substring(0, 30) + "..." : questionText) + (variants != null ? " | [Есть варианты]" : ""));
                }

                // ⬆️ 2. ВЫНЫРИВАЕМ ОБРАТНО НА ГЛАВНУЮ СТРАНИЦУ (где пагинация)
                driver.switchTo().defaultContent();

                int nextPage = currentPage + 1;
                List<WebElement> buttons = driver.findElements(By.xpath("//li[@p='" + nextPage + "']"));

                if (buttons.isEmpty()) {
                    hasNextPage = false;
                    break;
                }

                ((JavascriptExecutor) driver).executeScript("arguments[0].click();", buttons.get(0));
                Thread.sleep(2000);

                currentPage++;
            }

        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            System.out.println("🏁 Работа завершена.");
            driver.quit();
        }
    }

    private static void switchToQuestionsContext(WebDriver driver, WebDriverWait wait) {
        driver.switchTo().defaultContent();

        List<WebElement> frames = driver.findElements(By.id("questions_container"));

        if (!frames.isEmpty()) {
            driver.switchTo().frame(frames.get(0));
            wait.until(ExpectedConditions.presenceOfElementLocated(By.className("qblock")));
            System.out.println("📦 Работаем внутри iframe");
        } else {
            wait.until(ExpectedConditions.presenceOfElementLocated(By.className("qblock")));
            System.out.println("📦 Работаем в основном DOM");
        }
    }


}

