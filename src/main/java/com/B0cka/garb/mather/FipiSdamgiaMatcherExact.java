//package com.B0cka.garb.mather;
//
//import java.sql.*;
//import java.util.ArrayList;
//import java.util.List;
//
//public class FipiSdamgiaMatcherExact {
//
//    private static final String DB_URL  = "jdbc:postgresql://localhost:5432/ege";
//    private static final String DB_USER = "postgres";
//    private static final String DB_PASS = "postgres";
//
//    public static void main(String[] args) {
//        try (Connection conn = DriverManager.getConnection(DB_URL, DB_USER, DB_PASS)) {
//            conn.setAutoCommit(true);
//            initSchema(conn);
//
//            int total = countFipiWithoutAnswer(conn);
//            System.out.println("FIPI заданий без ответа: " + total);
//
//            matchAll(conn);
//
//        } catch (Exception e) {
//            System.err.println("Глобальная ошибка матчинга: " + e.getMessage());
//            e.printStackTrace();
//        }
//    }
//
//    private static void initSchema(Connection conn) throws SQLException {
//        try (Statement st = conn.createStatement()) {
//
//            String createLinks = """
//                CREATE TABLE IF NOT EXISTS ege_task_links (
//                    id           BIGSERIAL PRIMARY KEY,
//                    fipi_id      BIGINT NOT NULL,
//                    sdamgia_id   BIGINT NOT NULL,
//                    match_type   TEXT   NOT NULL, -- 'EXACT'
//                    created_at   TIMESTAMPTZ DEFAULT now()
//                )
//                """;
//            st.execute(createLinks);
//        }
//    }
//
//    private static int countFipiWithoutAnswer(Connection conn) throws SQLException {
//        String sql = """
//            SELECT COUNT(*)
//            FROM ege_tasks
//            WHERE source = 'FIPI'
//              AND (answer IS NULL OR answer = '')
//            """;
//        try (Statement st = conn.createStatement();
//             ResultSet rs = st.executeQuery(sql)) {
//            rs.next();
//            return rs.getInt(1);
//        }
//    }
//
//    private static void matchAll(Connection conn) throws SQLException {
//        String selectFipi = """
//            SELECT id, text_canon, text_raw
//            FROM ege_tasks
//            WHERE source = 'FIPI'
//              AND (answer IS NULL OR answer = '')
//            ORDER BY id
//            """;
//
//        try (Statement st = conn.createStatement();
//             ResultSet rs = st.executeQuery(selectFipi)) {
//
//            int processed = 0;
//            int matched   = 0;
//
//            while (rs.next()) {
//                long   fipiId   = rs.getLong("id");
//                String canon    = rs.getString("text_canon");
//                String raw      = rs.getString("text_raw");
//
//                List<MatchCandidate> cands = findExactSdamgiaMatches(conn, canon);
//                processed++;
//
//                if (cands.isEmpty()) {
//                    System.out.printf("NO MATCH: FIPI %d | %s%n", fipiId, shorten(raw, 80));
//                } else {
//                    // берём первого, но предупреждаем, если их больше одного
//                    MatchCandidate cand = cands.get(0);
//                    if (cands.size() > 1) {
//                        System.out.printf(
//                                "MULTI MATCH: FIPI %d -> %d SDAMGIA задач, беру первую id=%d | текст: %s%n",
//                                fipiId, cands.size(), cand.sdamgiaId, shorten(raw, 80)
//                        );
//                    }
//
//                    if (cand.answer != null && !cand.answer.isBlank()) {
//                        copyAnswerToFipi(conn, fipiId, cand);
//                        insertLink(conn, fipiId, cand.sdamgiaId);
//
//                        matched++;
//                        System.out.printf(
//                                "MATCH OK: FIPI %d ⇔ SDAMGIA %d | ans=%s%n",
//                                fipiId, cand.sdamgiaId, shorten(cand.answer, 20)
//                        );
//                    } else {
//                        System.out.printf(
//                                "MATCH W/O ANSWER: FIPI %d ⇔ SDAMGIA %d, но у SDAMGIA нет ответа%n",
//                                fipiId, cand.sdamgiaId
//                        );
//                    }
//                }
//
//                if (processed % 50 == 0) {
//                    System.out.printf("Обработано FIPI: %d, сматчено: %d%n", processed, matched);
//                }
//            }
//            System.out.printf("Матчинг завершён. Всего обработано: %d, сматчено: %d%n", processed, matched);
//        }
//    }
//
//    private static List<MatchCandidate> findExactSdamgiaMatches(Connection conn, String fipiCanon)
//            throws SQLException {
//        String sql = """
//            SELECT id, answer, explanation
//            FROM ege_tasks
//            WHERE source = 'SDAMGIA'
//              AND text_canon = ?
//            """;
//        try (PreparedStatement ps = conn.prepareStatement(sql)) {
//            ps.setString(1, fipiCanon);
//            try (ResultSet rs = ps.executeQuery()) {
//                List<MatchCandidate> list = new ArrayList<>();
//                while (rs.next()) {
//                    long   id   = rs.getLong("id");
//                    String ans  = rs.getString("answer");
//                    String expl = rs.getString("explanation");
//                    list.add(new MatchCandidate(id, ans, expl));
//                }
//                return list;
//            }
//        }
//    }
//
//    private static void copyAnswerToFipi(Connection conn, long fipiId, MatchCandidate cand) throws SQLException {
//        String sql = """
//            UPDATE ege_tasks
//            SET answer = ?,
//                -- если хочешь пометить, откуда ответ:
//                explanation = COALESCE(explanation, '') ||
//                    CASE WHEN ? IS NOT NULL AND ? <> ''
//                         THEN E'\\n[FROM_SDAMGIA id=' || ? || ']'
//                         ELSE ''
//                    END
//            WHERE id = ?
//            """;
//        try (PreparedStatement ps = conn.prepareStatement(sql)) {
//            ps.setString(1, cand.answer);
//            ps.setString(2, cand.explanation);
//            ps.setString(3, cand.explanation);
//            ps.setLong(4, cand.sdamgiaId);
//            ps.setLong(5, fipiId);
//            ps.executeUpdate();
//        }
//    }
//
//    private static void insertLink(Connection conn, long fipiId, long sdamgiaId) throws SQLException {
//        String sql = """
//            INSERT INTO ege_task_links (fipi_id, sdamgia_id, match_type)
//            VALUES (?, ?, 'EXACT')
//            """;
//        try (PreparedStatement ps = conn.prepareStatement(sql)) {
//            ps.setLong(1, fipiId);
//            ps.setLong(2, sdamgiaId);
//            ps.executeUpdate();
//        }
//    }
//
//    private static String shorten(String s, int len) {
//        if (s == null) return "";
//        s = s.replace("\n", " ").trim();
//        if (s.length() <= len) return s;
//        return s.substring(0, len) + "...";
//    }
//
//    private static class MatchCandidate {
//        long   sdamgiaId;
//        String answer;
//        String explanation;
//
//        MatchCandidate(long id, String ans, String expl) {
//            this.sdamgiaId  = id;
//            this.answer     = ans;
//            this.explanation = expl;
//        }
//    }
//}