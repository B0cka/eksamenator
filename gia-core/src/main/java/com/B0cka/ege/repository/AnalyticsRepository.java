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
                     AND t.grade = :grade       
                     AND t.subject = :subject     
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


    @Query(value = """
    WITH all_attempts AS (
        SELECT 
            t.task_type,
            t.grade,
            t.subject,
            st.correct,
            st.answered_at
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
    WITH all_attempts AS(
        SELECT
            t.grade,
            t.subject
        FROM solved_tasks st
        JOIN ege_tasks t ON t.id = st.task_id
        WHERE st.user_id = :userId
          AND st.myself = true
          AND t.grade = :grade
          AND t.subject = :subject
    
        UNION ALL
    
        SELECT
            t.grade,
            t.subject,
        FROM variant_answers va
        JOIN variant_submissions vs ON vs.id = va.submission_id
        JOIN ege_tasks t ON t.id = va.task_id
        WHERE vs.user_id = :userId
          AND t.grade = :grade
          AND t.subject = :subject
    )
    SELECT COUNT(*) FROM all_attempts;
    """, nativeQuery = true)
    Long allSolvedTasks( @Param("userId") String userId,
                         @Param("grade") Long grade,
                         @Param("subject") String subject);

    @Query(value = """
    WITH all_attempts AS(
        SELECT
            t.grade,
            t.subject
            t.solved_at
        FROM solved_tasks st
        JOIN ege_tasks t ON t.id = st.task_id
        WHERE st.user_id = :userId
          AND st.myself = true
          AND t.grade = :grade
          AND t.subject = :subject
    
        UNION ALL
    
        SELECT
            t.grade,
            t.subject,
        FROM variant_answers va
        JOIN variant_submissions vs ON vs.id = va.submission_id
        JOIN ege_tasks t ON t.id = va.task_id
        WHERE vs.user_id = :userId
          AND t.grade = :grade
          AND t.subject = :subject
    )
    SELECT COUNT(*) 
        FROM all_attempts
        WHERE all_attempts.solved_at between DATE_SUB( CURDATE() , INTERVAL :time DAY) AND CURDATE();

    """, nativeQuery = true)
    Long allSolvedTasksByTime( @Param("userId") String userId,
                         @Param("grade") Long grade,
                         @Param("subject") String subject,
                         @Param("time") Long time);

    @Query(value = """
    WITH all_attempts AS (
        SELECT
            t.grade,
            t.subject,
            st.answered_at
        FROM solved_tasks st
        JOIN ege_tasks t ON t.id = st.task_id
        WHERE st.user_id = :userId
          AND st.myself = true
          AND t.grade = :grade
          AND t.subject = :subject
        
        UNION ALL
        
        SELECT 
            t.grade,
            t.subject,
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
            grade,
            subject,
            answered_at,
            ROW_NUMBER() OVER (
                PARTITION BY grade, subject 
                ORDER BY answered_at DESC
            ) AS rn
        FROM all_attempts
    )
    SELECT 
        COUNT(*) AS "totalAttempts",
        answered_at AS "solvedTime"
    FROM ranked
    WHERE solvedTime between DATE_SUB( CURDATE() , INTERVAL :time DAY) AND CURDATE();
    """, nativeQuery = true)
    List<ActivityAnalProjection> activityUser(@Param("userId") String userId,
                                              @Param("grade") Long grade,
                                              @Param("subject") String subject,
                                              @Param("time") Long time);

}