//package com.B0cka.garb;
//
//import io.github.bonigarcia.wdm.WebDriverManager;
//import org.openqa.selenium.By;
//import org.openqa.selenium.JavascriptExecutor;
//import org.openqa.selenium.WebDriver;
//import org.openqa.selenium.WebElement;
//import org.openqa.selenium.chrome.ChromeDriver;
//import org.openqa.selenium.chrome.ChromeOptions;
//import org.openqa.selenium.support.ui.ExpectedConditions;
//import org.openqa.selenium.support.ui.WebDriverWait;
//
//import java.time.Duration;
//import java.util.ArrayList;
//import java.util.List;
//import java.util.concurrent.CompletableFuture;
//import java.util.concurrent.ExecutorService;
//import java.util.concurrent.Executors;
//
//public class FipiParserFinalBoss {
//
//    // 🔥 КОЛИЧЕСТВО ПОТОКОВ (Для CPU ставь 2 или 3. Больше - комп может зависнуть)
//    private static final int THREAD_COUNT = 1;
//
//    public static void main(String[] args) {
//        // Создаем пул потоков
//        ExecutorService executor = Executors.newFixedThreadPool(THREAD_COUNT);
//
//        WebDriverManager.chromedriver().setup();
//        ChromeOptions options = new ChromeOptions();
//        options.addArguments("--disable-blink-features=AutomationControlled");
//
//        WebDriver driver = new ChromeDriver(options);
//
//        try {
//            String url = "https://ege.fipi.ru/bank/index.php?proj=AF0ED3F2557F8FFC4C06F80B6803FD26";
//            System.out.println("🚀 Загружаю ФИПИ... (Потоков: " + THREAD_COUNT + ")");
//            driver.get(url);
//
//            WebDriverWait wait = new WebDriverWait(driver, Duration.ofSeconds(20));
//            wait.until(ExpectedConditions.presenceOfElementLocated(By.id("questions_container")));
//
//            int currentPage = 1;
//            boolean hasNextPage = true;
//
//            while (hasNextPage) {
//                System.out.println("\n--- Страница " + currentPage + " ---");
//                long startTime = System.currentTimeMillis();
//
//                // 1. Сначала работает Selenium (в одном потоке)
//                switchToQuestionsContext(driver, wait);
//                List<WebElement> blocks = driver.findElements(By.className("qblock"));
//
//                // Собираем данные в память, чтобы освободить Selenium
//                List<TaskData> tasksOnPage = new ArrayList<>();
//
//                for (WebElement block : blocks) {
//                    try {
//                        String rawId = block.getAttribute("id");
//                        String cleanId = (rawId != null && rawId.startsWith("q")) ? rawId.substring(1) : rawId;
//
//                        String questionText = "[Текст не найден]";
//                        try {
//                            questionText = block.findElement(By.className("cell_0")).getText().trim();
//                            questionText = questionText.replace("\n", " ").replace("\r", " ");
//                        } catch (Exception e) {}
//
//                        tasksOnPage.add(new TaskData(cleanId, questionText));
//                    } catch (Exception e) {
//                        System.err.println("Ошибка при чтении блока HTML: " + e.getMessage());
//                    }
//                }
//
//                System.out.println("📥 Считано заданий: " + tasksOnPage.size() + ". Запускаю обработку...");
//
//                // 2. Теперь запускаем многопоточность для AI
//                List<CompletableFuture<Void>> futures = new ArrayList<>();
//
//                for (TaskData task : tasksOnPage) {
//                    CompletableFuture<Void> future = CompletableFuture.runAsync(() -> {
//                        processTask(task);
//                    }, executor);
//                    futures.add(future);
//                }
//
//                // Ждем завершения всех потоков на этой странице
//                CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();
//
//                long duration = (System.currentTimeMillis() - startTime) / 1000;
//                System.out.println("⏱️ Страница обработана за " + duration + " сек.");
//
//                // 3. Листаем страницу (Снова Selenium)
//                driver.switchTo().defaultContent();
//                int nextPage = currentPage + 1;
//                String xpath = "//li[contains(@class, 'button') and @p='" + nextPage + "']";
//                List<WebElement> buttons = driver.findElements(By.xpath(xpath));
//
//                if (buttons.isEmpty()) {
//                    System.out.println("🏁 Кнопка " + nextPage + " не найдена. Парсинг завершен.");
//                    hasNextPage = false;
//                    break;
//                }
//
//                WebElement nextButton = buttons.get(0);
//                ((JavascriptExecutor) driver).executeScript("arguments[0].scrollIntoView({block: 'center'});", nextButton);
//                ((JavascriptExecutor) driver).executeScript("arguments[0].click();", nextButton);
//
//                Thread.sleep(2000);
//                currentPage++;
//            }
//
//        } catch (Exception e) {
//            e.printStackTrace();
//        } finally {
//            System.out.println("🏁 Программа завершена.");
//            executor.shutdown(); // Обязательно останавливаем потоки
//            driver.quit();
//        }
//    }
//
//    // Метод, который выполняется в отдельном потоке
//    private static void processTask(TaskData task) {
//        try {
//            TaskType type = TaskType.detect(task.text);
//            String aiAnswer = "---";
//
//            if (type != TaskType.UNKNOWN && type != TaskType.TASK_TEXT) {
//                // System.out.print("."); // Индикатор работы (можно убрать)
//                aiAnswer = GroqSolver.solve(type, task.text);
//
//                if (aiAnswer != null) {
//                    aiAnswer = aiAnswer.replace("\n", " ").replace("\r", "").trim();
//                }
//            }
//
//            // Синхронизированный вывод, чтобы строки в консоли не наезжали друг на друга
//            printResult(task.id, type.getTitle(), aiAnswer, task.text);
//
//        } catch (Exception e) {
//            System.err.println("Error processing task " + task.id + ": " + e.getMessage());
//        }
//    }
//
//    private static synchronized void printResult(String id, String typeTitle, String answer, String text) {
//        System.out.println(String.format("ID %-6s | DIR %-20s | AI %-15s | ? %s",
//                id,
//                typeTitle,
//                (answer.length() > 15 ? answer.substring(0, 15) + ".." : answer),
//                (text.length() > 40 ? text.substring(0, 40) + "..." : text)
//        ));
//    }
//
//    private static void switchToQuestionsContext(WebDriver driver, WebDriverWait wait) {
//        driver.switchTo().defaultContent();
//        List<WebElement> frames = driver.findElements(By.id("questions_container"));
//        if (!frames.isEmpty()) {
//            driver.switchTo().frame(frames.get(0));
//            try {
//                wait.until(ExpectedConditions.presenceOfElementLocated(By.className("qblock")));
//            } catch (Exception e) {}
//        } else {
//            System.out.println("Фрейм questions_container не найден, ищем в корне...");
//        }
//    }
//
//    // Простой класс для хранения данных (чтобы передать в поток)
//    public static class TaskData {
//        public String externalId;
//        String id;
//        String text;
//        public TaskData(String id, String text) { this.id = id; this.text = text; }
//    }
//
//    // Твой Enum (Я немного оптимизировал порядок проверок)
//    public enum TaskType {
//        // Сначала проверяем сложные и уникальные
//        TASK_8("Синтаксис (8)", List.of("грамматические ошибки", "установите соответствие")),
//        TASK_26("Рецензия (26)", List.of("рецензия", "тропы", "средство выразительности")),
//        TASK_4("Ударения (4)", List.of("постановке ударения", "ударный гласный")),
//        TASK_5("Паронимы (5)", List.of("пароним")),
//        TASK_6("Лексика (6)", List.of("исключите лишнее", "замените неверно")),
//        TASK_7("Морфология (7)", List.of("формы слова")),
//        TASK_24("Фразеологизмы (24)", List.of("фразеологизм")),
//
//        // Потом пунктуация (частая)
//        TASK_16_21("Пунктуация (16-21)", List.of("знаки препинания", "запятые", "двоеточие", "тире")),
//
//        // В конце орфография (чтобы не путать с другими)
//        TASK_13("НЕ / НИ (13)", List.of("не с выделенным", "не со словом")),
//        TASK_14("Слитно/Раздельно (14)", List.of("оба выделенных", "слитно", "через дефис")),
//        TASK_15("Н и НН (15)", List.of("НН", "одна буква Н")),
//        TASK_9_12("Корни/Суф/Прист (9-12)", List.of("пропущена одна", "одного ряда")),
//
//        TASK_TEXT("Текст", List.of("прочитайте текст", "выполните задания")),
//        UNKNOWN("ХЗ что это", List.of());
//
//        private final String title;
//        private final List<String> keywords;
//
//        TaskType(String title, List<String> keywords) {
//            this.title = title;
//            this.keywords = keywords;
//        }
//        public String getTitle() { return title; }
//        public static TaskType detect(String questionText) {
//            if (questionText == null) return UNKNOWN;
//            String lower = questionText.toLowerCase();
//            for (TaskType type : values()) {
//                for (String k : type.keywords) {
//                    if (lower.contains(k.toLowerCase())) return type;
//                }
//            }
//            return UNKNOWN;
//        }
//    }
//}