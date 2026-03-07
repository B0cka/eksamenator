//package com.B0cka.garb.fipi;
//
//import com.B0cka.garb.FipiParserFinalBoss;
//import com.B0cka.garb.OllamaSolver;
//import io.github.bonigarcia.wdm.WebDriverManager;
//import org.openqa.selenium.WebDriver;
//import org.openqa.selenium.chrome.ChromeDriver;
//import org.openqa.selenium.chrome.ChromeOptions;
//import org.openqa.selenium.support.ui.WebDriverWait;
//
//import java.sql.*;
//import java.time.Duration;
//
//public class FipiSolveJob {
//
//    // ====== НАСТРОЙКИ БД ======
//    private static final String DB_URL  = "jdbc:postgresql://localhost:5432/ege";
//    private static final String DB_USER = "postgres";
//    private static final String DB_PASS = "postgres";
//
//    // Сколько задач максимум решать за один запуск (0 = без лимита)
//    private static final int MAX_TASKS = 50;
//
//    // Маркер "неправильного" ответа
//    private static final String WRONG_MARK = "11111111111";
//
//    public static void main(String[] args) {
//        WebDriverManager.chromedriver().setup();
//        ChromeOptions options = new ChromeOptions();
//        options.addArguments("--disable-blink-features=AutomationControlled");
//        options.addArguments("--start-maximized");
//
//        WebDriver driver = new ChromeDriver(options);
//        WebDriverWait wait = new WebDriverWait(driver, Duration.ofSeconds(15));
//
//        try (Connection conn = DriverManager.getConnection(DB_URL, DB_USER, DB_PASS)) {
//            conn.setAutoCommit(true);
//            runSolveLoop(conn, driver, wait);
//        } catch (Exception e) {
//            e.printStackTrace();
//        } finally {
//            driver.quit();
//        }
//    }
//
//    private static void runSolveLoop(Connection conn,
//                                     WebDriver driver,
//                                     WebDriverWait wait) throws SQLException {
//
//        String sql = """
//            SELECT id, external_id, text_raw
//            FROM ege_tasks
//            WHERE source = 'FIPI'
//              AND (answer IS NULL OR answer = '')
//            ORDER BY id
//            """ + (MAX_TASKS > 0 ? "LIMIT " + MAX_TASKS : "");
//
//        try (Statement st = conn.createStatement();
//             ResultSet rs = st.executeQuery(sql)) {
//
//            int total = 0;
//            int accepted = 0;
//            int rejected = 0;
//            int skipped = 0;
//
//            while (rs.next()) {
//                long   id         = rs.getLong("id");
//                String externalId = rs.getString("external_id");
//                String textRaw    = rs.getString("text_raw");
//
//                total++;
//
//                FipiParserFinalBoss.TaskType type =
//                        FipiParserFinalBoss.TaskType.detect(textRaw);
//
//                if (shouldSkip(type, textRaw)) {
//                    skipped++;
//                    System.out.printf("SKIP   id=%d ext=%s type=%s%n",
//                            id, externalId, type.getTitle());
//                    continue;
//                }
//
//                String aiAnswer = OllamaSolver.solve(type, textRaw);
//                if (aiAnswer == null || aiAnswer.isBlank()
//                        || "ERROR".equals(aiAnswer) || "OLLAMA_DOWN".equals(aiAnswer)) {
//                    System.out.printf("AI_FAIL id=%d ext=%s type=%s ans=%s%n",
//                            id, externalId, type.getTitle(), aiAnswer);
//                    continue;
//                }
//
//                String aiShort = aiAnswer.replace("\n", " ");
//                if (aiShort.length() > 40) aiShort = aiShort.substring(0, 40) + "...";
//
//                System.out.printf("TRY   id=%d ext=%s type=%s / AI: %s%n",
//                        id, externalId, type.getTitle(), aiShort);
//
//                boolean ok;
//                try {
//                    ok = FipiAnswerChecker.checkAnswerOnFipi(driver, wait, externalId, aiAnswer);
//                } catch (Exception e) {
//                    System.err.printf("FIPI_ERR id=%d ext=%s: %s%n",
//                            id, externalId, e.getMessage());
//                    e.printStackTrace();
//                    continue;
//                }
//
//                if (ok) {
//                    accepted++;
//                    saveAnswer(conn, id, aiAnswer);
//                    System.out.printf("OK    id=%d ext=%s answer=%s%n",
//                            id, externalId, aiAnswer);
//                } else {
//                    rejected++;
//                    saveAnswer(conn, id, WRONG_MARK);
//                    System.out.printf("WRONG id=%d ext=%s answer=%s -> mark=%s%n",
//                            id, externalId, aiAnswer, WRONG_MARK);
//                }
//            }
//
//            System.out.println("=== Итог FipiSolveJob ===");
//            System.out.println("Всего задач:            " + total);
//            System.out.println("Пропущено (skip):       " + skipped);
//            System.out.println("Принято ФИПИ (OK):      " + accepted);
//            System.out.println("Отклонено ФИПИ (WRONG): " + rejected);
//        }
//    }
//
//    private static boolean shouldSkip(FipiParserFinalBoss.TaskType type, String textRaw) {
//        if (textRaw == null) return true;
//
//        if (textRaw.contains("Напишите сочинение")) return true;
//
//        return false;
//    }
//
//    private static void saveAnswer(Connection conn, long id, String answer) throws SQLException {
//        String upd = """
//            UPDATE ege_tasks
//            SET answer = ?
//            WHERE id = ?
//            """;
//        try (PreparedStatement ps = conn.prepareStatement(upd)) {
//            ps.setString(1, answer);
//            ps.setLong(2, id);
//            ps.executeUpdate();
//        }
//    }
//}