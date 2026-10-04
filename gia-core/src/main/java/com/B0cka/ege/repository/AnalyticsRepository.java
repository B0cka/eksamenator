package com.B0cka.ege.repository;

import com.B0cka.ege.entity.TaskEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface AnalyticsRepository extends JpaRepository<TaskEntity, Long>  {

    /**
     * Last eight graded answers per type across standalone practice and variants.
     * Repeated task IDs count as attempts, but not as additional distinct tasks.
     * Types without history have zero counts and null accuracy/lastAttemptAt.
     */
    @Query(value = """
        WITH scoped_tasks AS (
            SELECT id, task_type
            FROM ege_tasks
            WHERE grade = :grade
            AND subject = :subject
            AND task_type IS NOT NULL
            AND TRIM(task_type) <> ''
            AND task_type <> 'FIPI'
        ),
        all_attempts AS (
            SELECT t.task_type, t.id AS task_id, st.correct,
                   st.solved_at AS answered_at, st.id AS attempt_id, 0 AS source_order
            FROM solved_tasks st
            JOIN scoped_tasks t ON t.id = st.task_id
            WHERE st.user_id = :userId
            AND st.myself = true
            AND st.correct IS NOT NULL
            AND st.solved_at IS NOT NULL
            UNION ALL
            SELECT t.task_type, t.id AS task_id, va.correct,
                   vs.submitted_at AS answered_at, va.id AS attempt_id, 1 AS source_order
            FROM variant_answers va
            JOIN variant_submissions vs ON vs.id = va.submission_id
            JOIN scoped_tasks t ON t.id = va.task_id
            WHERE vs.user_id = :userId
            AND va.correct IS NOT NULL
            AND vs.submitted_at IS NOT NULL
        ),
        ranked AS (
            SELECT *,
                   ROW_NUMBER() OVER (
                       PARTITION BY task_type
                       ORDER BY answered_at DESC, source_order DESC, attempt_id DESC
                   ) AS rn
            FROM all_attempts
        )
        SELECT t.task_type AS "taskType",
               CAST(AVG(CASE WHEN r.correct = true THEN 1.0
                             WHEN r.correct = false THEN 0.0 END) AS double precision) AS "recentAccuracy",
               COUNT(r.attempt_id) AS "attemptCount",
               COUNT(DISTINCT r.task_id) AS "distinctTaskCount",
               MAX(r.answered_at) AS "lastAttemptAt"
        FROM (SELECT DISTINCT task_type FROM scoped_tasks) t
        LEFT JOIN ranked r ON r.task_type = t.task_type AND r.rn <= 8
        GROUP BY t.task_type
        ORDER BY t.task_type
    """, nativeQuery = true)
    List<RecentTypeStatsProjection> findRecentTypeStats(
            @Param("userId") String userId,
            @Param("grade") Long grade,
            @Param("subject") String subject
    );


    @Query(value = """
        WITH all_attempts AS (
            SELECT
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

            SELECT
                t.task_type,
                t.grade,
                t.subject,
                t.formulation,
                va.correct
            FROM variant_answers va
            JOIN variant_submissions vs ON vs.id = va.submission_id
            JOIN ege_tasks t ON t.id = va.task_id
            WHERE vs.user_id = :userId
              AND t.grade = :grade
              AND t.subject = :subject
        )
        SELECT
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
    List<WeaknessStatsProjection> findWeaknessStats(
            @Param("userId") String userId,
            @Param("grade") Long grade,
            @Param("subject") String subject
    );

    @Query(value = """
        WITH all_attempts AS (
            SELECT
                t.task_type,
                t.grade,
                t.subject,
                st.correct,
                st.solved_at AS answered_at
            FROM solved_tasks st
            JOIN ege_tasks t ON t.id = st.task_id
            WHERE st.user_id = :userId
              AND st.myself = true
              AND t.grade = :grade
              AND t.subject = :subject

            UNION ALL

            SELECT
                t.task_type,
                t.grade,
                t.subject,
                va.correct,
                vs.submitted_at AS answered_at
            FROM variant_answers va
            JOIN variant_submissions vs ON vs.id = va.submission_id
            JOIN ege_tasks t ON t.id = va.task_id
            WHERE vs.user_id = :userId
              AND t.grade = :grade
              AND t.subject = :subject
        ),
        ranked AS (
            SELECT
                task_type,
                grade,
                subject,
                correct,
                answered_at,
                ROW_NUMBER() OVER (
                    PARTITION BY task_type, grade, subject
                    ORDER BY answered_at DESC
                ) AS rn
            FROM all_attempts
        )
        SELECT
            task_type AS "taskType",
            grade AS "grade",
            subject AS "subject",
            COUNT(*) AS "totalAttempts",
            COUNT(CASE WHEN correct = true THEN 1 END) AS "correctCount",
            MAX(answered_at) AS "lastSolvedAt"
        FROM ranked
        WHERE rn <= 20
        GROUP BY task_type, grade, subject
        HAVING COUNT(*) >= 5
        """, nativeQuery = true)
    List<ForgettingStatsProjection> findForgettingStats(
            @Param("userId") String userId,
            @Param("grade") Long grade,
            @Param("subject") String subject
    );

    @Query(value = """
        WITH all_attempts AS (
            SELECT st.solved_at AS answered_at
            FROM solved_tasks st
            JOIN ege_tasks t ON t.id = st.task_id
            WHERE st.user_id = :userId AND st.myself = true
              AND t.grade = :grade AND t.subject = :subject

            UNION ALL

            SELECT vs.submitted_at AS answered_at
            FROM variant_answers va
            JOIN variant_submissions vs ON vs.id = va.submission_id
            JOIN ege_tasks t ON t.id = va.task_id
            WHERE vs.user_id = :userId
              AND t.grade = :grade AND t.subject = :subject
        )
        SELECT COUNT(*) FROM all_attempts
        """, nativeQuery = true)
    Long allSolvedTasks(
            @Param("userId") String userId,
            @Param("grade") Long grade,
            @Param("subject") String subject
    );

    @Query(value = """
        WITH all_attempts AS (
            SELECT st.solved_at AS answered_at
            FROM solved_tasks st
            JOIN ege_tasks t ON t.id = st.task_id
            WHERE st.user_id = :userId AND st.myself = true
              AND t.grade = :grade AND t.subject = :subject

            UNION ALL

            SELECT vs.submitted_at AS answered_at
            FROM variant_answers va
            JOIN variant_submissions vs ON vs.id = va.submission_id
            JOIN ege_tasks t ON t.id = va.task_id
            WHERE vs.user_id = :userId
              AND t.grade = :grade AND t.subject = :subject
        )
        SELECT COUNT(*) FROM all_attempts
        WHERE answered_at >= CURRENT_DATE - CAST(:time AS INTEGER) * INTERVAL '1 day'
          AND answered_at < CURRENT_DATE + INTERVAL '1 day'
        """, nativeQuery = true)
    Long allSolvedTasksByTime(
            @Param("userId") String userId,
            @Param("grade") Long grade,
            @Param("subject") String subject,
            @Param("time") Long time
    );

    @Query(value = """
        WITH all_attempts AS (
            SELECT st.solved_at AS answered_at
            FROM solved_tasks st
            JOIN ege_tasks t ON t.id = st.task_id
            WHERE st.user_id = :userId AND st.myself = true
              AND t.grade = :grade AND t.subject = :subject

            UNION ALL

            SELECT vs.submitted_at AS answered_at
            FROM variant_answers va
            JOIN variant_submissions vs ON vs.id = va.submission_id
            JOIN ege_tasks t ON t.id = va.task_id
            WHERE vs.user_id = :userId
              AND t.grade = :grade AND t.subject = :subject
        )
        SELECT
            DATE(answered_at) AS "solvedTime",
            COUNT(*) AS "totalAttempts"
        FROM all_attempts
        WHERE answered_at >= CURRENT_DATE - CAST(:time AS INTEGER) * INTERVAL '1 day'
          AND answered_at < CURRENT_DATE + INTERVAL '1 day'
        GROUP BY DATE(answered_at)
        ORDER BY DATE(answered_at)
        """, nativeQuery = true)
    List<ActivityAnalProjection> activityUser(
            @Param("userId") String userId,
            @Param("grade") Long grade,
            @Param("subject") String subject,
            @Param("time") Long time
    );
}