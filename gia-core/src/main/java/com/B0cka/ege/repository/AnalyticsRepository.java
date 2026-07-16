package com.B0cka.ege.repository;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface AnalyticsRepository {

    @Query(value = """

            WITH all_attempts AS (
                   SELECT\s
                       t.task_type,
                       t.grade,
                       t.subject,
                       t.formulation,
                       st.correct
                   FROM solved_tasks st
                   JOIN ege_tasks t ON t.id = st.task_id
                   WHERE st.user_id = :userId
                     AND st.myself = true
                     AND t.grade = :grade          
                     AND t.subject = :subject       
               
                   UNION ALL
               
                   SELECT\s
                       t.task_type,
                       t.grade,
                       t.subject,
                       t.formulation,
                       va.correct
                   FROM variant_answers va
                   JOIN variant_submissions vs ON vs.id = va.submission_id
                   JOIN ege_tasks t ON t.id = va.task_id
                   WHERE vs.user_id = :userId
                     AND t.grade = :grade           -- ДОБАВИЛИ
                     AND t.subject = :subject       -- ДОБАВИЛИ
               )
               SELECT\s
                   task_type AS "taskType",
                   grade AS "grade",
                   subject AS "subject",
                   MIN(formulation) AS "formulation",
                   COUNT(*) AS "totalAttempts",
                   COUNT(CASE WHEN correct = true THEN 1 END) AS "correctCount"
               FROM all_attempts
               GROUP BY task_type, grade, subject
               HAVING COUNT(*) >= 5
               ORDER BY (COUNT(CASE WHEN correct = true THEN 1 END)::float / COUNT(*)) ASC
               LIMIT 7
        """, nativeQuery = true)
    List<WeaknessStatsProjection> findWeaknessStats(@Param("userId") String userId, @Param("grade") Long grade, @Param("subject") String subject);
}