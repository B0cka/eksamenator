//package com.B0cka.garb.sdamGia; // лучше сделать lower-case: com.b0cka.garb.sdamgia
//
//import org.jsoup.Jsoup;
//import org.jsoup.nodes.Document;
//import org.jsoup.nodes.Element;
//import org.jsoup.select.Elements;
//
//import java.sql.*;
//import java.time.Duration;
//import java.util.ArrayList;
//import java.util.List;
//import java.util.regex.Matcher;
//import java.util.regex.Pattern;
//
//public class SdamGiaToPostgres {
//
//    // ====== НАСТРОЙКИ БД ======
//    private static final String DB_URL  = "jdbc:postgresql://localhost:5432/ege";
//    private static final String DB_USER = "postgres";
//    private static final String DB_PASS = "postgres";
//
//    // ====== НАСТРОЙКИ SDAMGIA ======
//    private static final String COOKIES =
//            "__ddg1_=nOu7DRRQikiJbbF3Hp8d; tmr_lvid=afa900ea05c75d919d13e2b94b791c1e; " +
//                    "tmr_lvidTS=1766322110802; _ym_uid=1766322111114094686; _ym_d=1766322111;";
//
//    private static final String USER_AGENT =
//            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
//                    "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";
//
//    private static final List<String> URLS = new ArrayList<>();
//
//    // Регулярка для типа (Тип 1, Тип 2, ...)
//    private static final Pattern TYPE_PATTERN = Pattern.compile("Тип\\s+(\\d+)");
//
//    static {
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52708724&nt=True&pub=False&print=true");
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52703190&nt=True&pub=False&print=true");
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52708852&nt=True&pub=False&print=true");
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52708883&nt=True&pub=False&print=true");
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52708930&nt=True&pub=False&print=true");
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52708939&nt=True&pub=False&print=true");
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52708952&nt=True&pub=False&print=true");
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52709427&nt=True&pub=False&print=true");
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52709352&nt=True&pub=False&print=true");
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52709370&nt=True&pub=False&print=true");
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52709385&nt=True&pub=False&print=true");
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52709466&nt=True&pub=False&print=true");
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52709479&nt=True&pub=False&print=true");
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52709496&nt=True&pub=False&print=true");
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52709508&nt=True&pub=False&print=true");
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52709517&nt=True&pub=False&print=true");
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52709533&nt=True&pub=False&print=true");
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52709543&nt=True&pub=False&print=true");
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52709562&nt=True&pub=False&print=true");
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52709576&nt=True&pub=False&print=true");
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52709592&nt=True&pub=False&print=true");
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52709603&nt=True&pub=False&print=true");
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52709620&nt=True&pub=False&print=true");
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52709638&nt=True&pub=False&print=true");
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52709649&nt=True&pub=False&print=true");
//        URLS.add("https://rus-ege.sdamgia.ru/test?id=52709666&nt=True&pub=False&print=true");
//    }
//
//    public static void main(String[] args) {
//        try (Connection conn = DriverManager.getConnection(DB_URL, DB_USER, DB_PASS)) {
//            conn.setAutoCommit(true);
//            initSchema(conn);
//
//            for (int i = 0; i < URLS.size(); i++) {
//                String url = URLS.get(i);
//                System.out.println("\n\n###########################");
//                System.out.println("ПАРСЮ ВАРИАНТ: " + (i + 1));
//                System.out.println("URL: " + url);
//                System.out.println("###########################");
//
//                parseTest(url, conn);
//            }
//
//        } catch (Exception e) {
//            System.err.println("Глобальная ошибка: " + e.getMessage());
//            e.printStackTrace();
//        }
//    }
//
//    private static void initSchema(Connection conn) throws SQLException {
//        try (Statement st = conn.createStatement()) {
//            String createTable = """
//                CREATE TABLE IF NOT EXISTS ege_tasks (
//                    id           BIGSERIAL PRIMARY KEY,
//                    source       TEXT NOT NULL,
//                    url          TEXT NOT NULL,
//                    external_id  TEXT,
//                    text_raw     TEXT NOT NULL,
//                    text_canon   TEXT NOT NULL,
//                    answer       TEXT,
//                    explanation  TEXT,
//                    created_at   TIMESTAMPTZ DEFAULT now()
//                );
//                """;
//            st.execute(createTable);
//        }
//    }
//
//    public static void parseTest(String url, Connection conn) {
//        try {
//            Document doc = Jsoup.connect(url)
//                    .userAgent(USER_AGENT)
//                    .header("Cookie", COOKIES)
//                    .maxBodySize(0)
//                    .timeout((int) Duration.ofSeconds(60).toMillis())
//                    .get();
//
//            Elements blocks = doc.select(".prob_maindiv");
//            System.out.println("Найдено заданий: " + blocks.size());
//
//            if (blocks.isEmpty()) {
//                System.out.println("ПУСТО! Возможно, куки протухли или защита сайта.");
//                return;
//            }
//
//            for (Element block : blocks) {
//                try {
//                    ParsedTask t = parseBlock(block, doc);
//                    if (t == null || t.text == null || t.text.length() < 5) continue;
//
//                    insertTask(conn, t, url);
//
//                    System.out.println("\n------------------------------");
//                    System.out.println("ID в варианте: " + t.externalId + " | type=" + t.taskType);
//                    System.out.println("[ЗАДАНИЕ HEAD]:\n" + truncateHead(t.text, 300));
//                    System.out.println("[ЗАДАНИЕ TAIL]:\n" + truncateTail(t.text, 300));
//                    System.out.println("ОТВЕТ: " + t.answer);
//                    if (t.explanation != null && !t.explanation.isEmpty()) {
//                        System.out.println("ПОЯСНЕНИЕ: " + truncate(t.explanation, 200));
//                    }
//
//                } catch (Exception ex) {
//                    System.err.println("Ошибка при разборе одного задания (" + url + "): " + ex.getMessage());
//                    ex.printStackTrace();
//                }
//            }
//
//            System.out.println("\nВариант обработан: " + url);
//
//        } catch (Exception e) {
//            System.err.println("Ошибка при загрузке варианта " + url + ": " + e.getMessage());
//            e.printStackTrace();
//        }
//    }
//
//
//    private static String truncateHead(String text, int len) {
//        if (text == null) return "";
//        String s = text.replace("\n", " ");
//        return s.length() <= len ? s : s.substring(0, len) + "...";
//    }
//
//    private static String truncateTail(String text, int len) {
//        if (text == null) return "";
//        String s = text.replace("\n", " ");
//        return s.length() <= len ? s : "..." + s.substring(s.length() - len);
//    }
//
//    private static ParsedTask parseBlock(Element block, Document doc) {
//        ParsedTask res = new ParsedTask();
//
//        // ===== ID в варианте =====
//        String realId = "???";
//        Element idEl = block.selectFirst(".prob_nums a");
//        if (idEl != null) realId = cleanText(idEl.text());
//        res.externalId = realId;
//
//        // ===== TYPE (Тип 1/2/...) =====
//        String taskType = null;
//        Element numsEl = block.selectFirst(".prob_nums");
//        if (numsEl != null) {
//            String numsText = numsEl.text();
//            if (numsText != null) {
//                numsText = numsText.replace('\u00A0', ' '); // NBSP -> space
//                Matcher m = TYPE_PATTERN.matcher(numsText);
//                if (m.find()) taskType = m.group(1);
//            }
//        }
//        res.taskType = taskType; // теперь не будет null, если матчится
//
//        // ===== FORMULATION / instruction из #body<num> =====
//        String blockId = block.id();          // maindivNNN
//        String num = blockId.replace("maindiv", "");
//        Element bodyEl = doc.selectFirst("#body" + num);
//
//        String instruction = "";
//        if (bodyEl != null) {
//            Element clone = bodyEl.clone();
//            clone.select(".solution, .prob_nums, .minor, .prob_answer").remove();
//
//            Element flexTable = clone.selectFirst(".wrap_flex_table");
//            if (flexTable != null) {
//                StringBuilder sb = new StringBuilder();
//                Elements columns = flexTable.select(".wrap_flex_table_col");
//                flexTable.remove();
//
//                clone.select("p").prepend("\\n");
//                String head = cleanText(clone.text());
//                if (!head.isEmpty()) sb.append(head).append("\n\n");
//
//                for (Element col : columns) {
//                    String colName = cleanText(col.select(".col_name").text());
//                    if (!colName.isEmpty()) sb.append(colName).append(":\n");
//
//                    Element colContent = col.selectFirst(".col_content");
//                    if (colContent != null) {
//                        colContent.select("p").prepend("\\n");
//                        colContent.select("br").append("\\n");
//                        sb.append(cleanText(colContent.text())).append("\n\n");
//                    }
//                }
//                instruction = sb.toString();
//            } else {
//                clone.select("p").prepend("\\n");
//                clone.select("br").append("\\n");
//                clone.select(".left_margin").prepend("\\n");
//                instruction = clone.text();
//            }
//
//            instruction = cleanText(instruction)
//                    .replace("\\n", "\n")
//                    .replace("\n ", "\n")
//                    .trim();
//        }
//
//        // ===== CONTEXT / большой текст =====
//        // САМЫЙ НАДЁЖНЫЙ: #text<externalId> (как на твоём скрине text49955)
//        String context = "";
//        if (realId != null && !realId.isBlank() && !"???".equals(realId)) {
//            Element ctxEl = block.selectFirst("#text" + realId);
//            if (ctxEl == null) ctxEl = doc.selectFirst("#text" + realId); // на всякий
//            context = extractNiceText(ctxEl);
//        }
//
//        // fallback (если вдруг нет #text<id>)
//        if (context.isBlank()) {
//            context = extractNiceText(block.selectFirst(".probtext[data-text_id]"));
//        }
//        if (context.isBlank()) {
//            context = extractNiceText(block.selectFirst(".probtext"));
//        }
//
//        // ===== СКЛЕЙКА как ты хотел: сначала формулировка, потом большой текст =====
//        String qText = mergeNoDupTopBottom(instruction, context);
//
//        res.text = qText;
//        res.textCanon = canonicalize(qText);
//
//        // ===== ANSWER + EXPLANATION (как было) =====
//        String answer = "СКРЫТ";
//        String explanation = null;
//
//        Element answerEl = block.selectFirst(".answer");
//        if (answerEl != null) {
//            answer = cleanText(answerEl.text().replace("Ответ:", ""));
//        }
//
//        Element solEl = block.selectFirst(".solution");
//        if (solEl != null) {
//            if (answerEl == null && solEl.text().contains("Ответ:")) {
//                String txt = solEl.text();
//                answer = txt.substring(txt.lastIndexOf("Ответ:")).replace("Ответ:", "").trim();
//            }
//
//            Element solClone = solEl.clone();
//            solClone.select("p").prepend("\\n");
//            solClone.select("br").append("\\n");
//
//            String rawSol = solClone.text();
//            if (rawSol.contains("Ответ:")) {
//                rawSol = rawSol.substring(0, rawSol.lastIndexOf("Ответ:"));
//            }
//
//            explanation = cutJunkTheory(rawSol);
//        }
//
//        if (answer != null) {
//            if (answer.endsWith(".")) answer = answer.substring(0, answer.length() - 1);
//            if (answer.contains("|")) answer = answer.split("\\|")[0];
//            answer = answer.trim();
//        }
//
//        res.answer = answer;
//        res.explanation = explanation;
//
//        return res;
//    }
//
//    private static String extractNiceText(Element el) {
//        if (el == null) return "";
//        Element c = el.clone();
//        c.select("p").prepend("\\n");
//        c.select("br").append("\\n");
//        c.select(".left_margin").prepend("\\n");
//        return cleanText(c.text())
//                .replace("\\n", "\n")
//                .replace("\n ", "\n")
//                .trim();
//    }
//
//    private static String mergeNoDupTopBottom(String top, String bottom) {
//        String a = (top == null) ? "" : top.trim();
//        String b = (bottom == null) ? "" : bottom.trim();
//        if (a.isEmpty()) return b;
//        if (b.isEmpty()) return a;
//
//        String aCmp = a.replaceAll("\\s+", " ").trim();
//        String bCmp = b.replaceAll("\\s+", " ").trim();
//
//        if (aCmp.contains(bCmp)) return a;
//        if (bCmp.contains(aCmp)) return b;
//
//        return (a + "\n\n" + b).trim();
//    }
//
//    private static String mergeNoDup(String a, String b) {
//        String aa = (a == null) ? "" : a.trim();
//        String bb = (b == null) ? "" : b.trim();
//        if (aa.isEmpty()) return bb;
//        if (bb.isEmpty()) return aa;
//
//        String aCmp = aa.replaceAll("\\s+", " ");
//        String bCmp = bb.replaceAll("\\s+", " ");
//
//        if (aCmp.contains(bCmp)) return aa;
//        if (bCmp.contains(aCmp)) return bb;
//
//        return (aa + "\n\n" + bb).trim();
//    }
//
//    private static void insertTask(Connection conn, ParsedTask t, String url) throws SQLException {
//        String sql = """
//            INSERT INTO ege_tasks (source, url, external_id, text_raw, text_canon, answer, explanation)
//            VALUES (?, ?, ?, ?, ?, ?, ?)
//            """;
//
//        try (PreparedStatement ps = conn.prepareStatement(sql)) {
//            ps.setString(1, "SDAMGIA");
//            ps.setString(2, url);
//            ps.setString(3, t.externalId);
//            ps.setString(4, t.text);
//            ps.setString(5, t.textCanon);
//            ps.setString(6, t.answer);
//            ps.setString(7, t.explanation);
//            ps.executeUpdate();
//        }
//    }
//
//    private static String cleanText(String text) {
//        if (text == null) return "";
//        return text
//                .replace("\u00AD", "")
//                .replace("\u00A0", " ")
//                .replace("\u200B", "")
//                .trim();
//    }
//
//    private static String canonicalize(String text) {
//        if (text == null) return "";
//        String s = cleanText(text).toLowerCase();
//        s = s.replaceAll("[«»\"'()\\[\\]]", " ");
//        s = s.replaceAll("\\d+", "0");
//        s = s.replaceAll("[.,:;!?]", " ");
//        s = s.replaceAll("\\s+", " ").trim();
//        return s;
//    }
//
//    private static String truncate(String text, int len) {
//        if (text == null) return "";
//        String s = text.replace("\n", " ");
//        if (s.length() <= len) return s;
//        return s.substring(0, len) + "...";
//    }
//
//    private static String cutJunkTheory(String text) {
//        if (text == null) return null;
//        String clean = cleanText(text).replace("\\n", "\n").replace("\n ", "\n");
//
//        String[] stopPhrases = {
//                "Пример 1:", "Пример 2:", "Правило 1", "Правило 2",
//                "Примечание для учителей", "Пункт правила",
//                "8.1.", "8.2.", "8.3.", "8.4.", "8.5.", "8.6.",
//                "ВВЕДЕНИЕ.", "Приводимые ниже типы ошибок"
//        };
//
//        int cutIndex = clean.length();
//        boolean found = false;
//        for (String phrase : stopPhrases) {
//            int idx = clean.indexOf(phrase);
//            if (idx != -1 && idx < cutIndex) {
//                cutIndex = idx;
//                found = true;
//            }
//        }
//        if (found) clean = clean.substring(0, cutIndex);
//        return clean.trim();
//    }
//
//    private static class ParsedTask {
//        String externalId;
//        String taskType;
//        String text;
//        String textCanon;
//        String answer;
//        String explanation;
//    }
//}