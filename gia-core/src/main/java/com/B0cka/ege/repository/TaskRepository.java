package com.B0cka.ege.repository;

import com.B0cka.ege.entity.TaskEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.Set;

@Repository
public interface TaskRepository extends JpaRepository<TaskEntity, Long> {

    @EntityGraph(attributePaths = {"images"})
    List<TaskEntity> findAllById(Iterable<Long> ids);

    @Query("SELECT t.id as id, t.taskType as taskType, t.grade as grade, t.subject as subject FROM TaskEntity t")
    List<TaskIdTypeAndGradeAndSubject> findAllIdsAndTypesAndGradesAndSubject();

    @EntityGraph(attributePaths = {"images"})
    List<TaskEntity> findAllByExternalIdIn(List<String> externalIds);

    @Query(value = """
    SELECT
        task_type AS type,
        COUNT(*) AS "sumCount",
        COUNT(CASE WHEN answer IS NOT NULL AND TRIM(answer) <> '' THEN 1 END) AS solved,
        COUNT(CASE WHEN answer IS NULL OR TRIM(answer) = '' THEN 1 END) AS "notSolved"
    FROM ege_tasks
    WHERE (:source IS NULL OR source = :source)
      AND (:subject IS NULL OR subject = :subject)
      AND (:grade IS NULL OR grade = :grade)
    GROUP BY task_type
    ORDER BY 
        CASE WHEN task_type = 'FIPI' THEN 1 ELSE 0 END,
        NULLIF(task_type, 'FIPI')::INTEGER NULLS LAST
    """, nativeQuery = true)
    List<TaskStatsProjection> getStatsGroupedByType(
            @Param("source") String source,
            @Param("subject") String subject,
            @Param("grade") Long grade);

    interface TaskIdTypeAndGradeAndSubject {
        Long getId();
        String getTaskType();
        Long getGrade();
        String getSubject();
    }

    @EntityGraph(attributePaths = {"images"})
    Optional<TaskEntity> findByExternalIdAndGradeAndSubject(String externalId, Long grade, String subject);

    @EntityGraph(attributePaths = {"images"})
    @Query("""
        SELECT t FROM TaskEntity t 
        WHERE t.taskType = :taskType 
        AND t.subject = :subject 
        AND (t.answer IS NULL OR t.answer = '')
    """)
    List<TaskEntity> findUnsolvedByTypeAndSubjectWithImages(
            @Param("taskType") String taskType,
            @Param("subject") String subject,
            Pageable pageable
    );

    /**
     * Статистика по типам задач: сколько всего, сколько решено, сколько не решено.
     * Фильтрует по subject и grade (опционально).
     * Исключает taskType = 'FIPI' (неклассифицированные) и NULL.
     */
    @Query(value = """
    SELECT 
        task_type AS type,
        COUNT(*) AS "totalCount",
        COUNT(CASE WHEN answer IS NOT NULL AND TRIM(answer) <> '' THEN 1 END) AS "solvedCount",
        COUNT(CASE WHEN answer IS NULL OR TRIM(answer) = '' THEN 1 END) AS "unsolvedCount"
    FROM ege_tasks
    WHERE task_type IS NOT NULL 
        AND task_type <> 'FIPI'
        AND (:subject IS NULL OR subject = :subject)
        AND (:grade IS NULL OR grade = :grade)
    GROUP BY task_type
    ORDER BY 
        CASE WHEN task_type ~ '^[0-9]+$' THEN 0 ELSE 1 END,
        CASE WHEN task_type ~ '^[0-9]+$' THEN task_type::INTEGER ELSE 9999 END,
        task_type
    """, nativeQuery = true)
    List<TaskTypeStatsProjection> getTaskTypeStats(
            @Param("subject") String subject,
            @Param("grade") Long grade);

    @Query("""
    SELECT DISTINCT t FROM TaskEntity t
    LEFT JOIN FETCH t.images
    WHERE (:subject IS NULL OR t.subject = :subject)
      AND (:grade IS NULL OR t.grade = :grade)
      AND (:source IS NULL OR t.source = :source)
      AND (t.answer IS NOT NULL AND TRIM(t.answer) <> '' OR t.answerType = UNKNOWN OR t.answerType = OPEN_ANSWER)
    """)
    Page<TaskEntity> findSolvedTasks(
            @Param("subject") String subject,
            @Param("grade") Long grade,
            @Param("source") String source,
            Pageable pageable);
    @Query("""
    SELECT t FROM TaskEntity t
    WHERE t.taskType = :taskType
    AND (t.answer IS NULL OR t.answer = '')
    AND (t.subject = :subject)
    ORDER BY t.id
    """)
    List<TaskEntity> findByTaskTypeAndAnswerIsNull(
            @Param("taskType") String taskType,
            @Param("subject") String subject,
            Pageable pageable);

    @Query("""
    SELECT t FROM TaskEntity t
    WHERE t.taskType = :taskType
    AND (:subject IS NULL OR t.subject = :subject)
    ORDER BY t.id
    """)
    List<TaskEntity> findByTaskTypeAndSubject(
            @Param("taskType") String taskType, @Param("subject") String subject,
            Pageable pageable);

    List<TaskEntity> findByExternalIdIn(List<String> externalIds);

    @EntityGraph(attributePaths = {"images"})
    @Query("""
            select t.id
            from TaskEntity t
            where t.grade = :grade and t.taskType = :type and t.subject = :subject
            """)
    List<Long> findIdsByGradeAndTaskTypeAndSubject(@Param("grade") Long grade, @Param("type") String type, @Param("subject") String subject);

    @Query("""
        select t.id as id, t.externalId as externalId, t.grade as grade, t.subject as subject
        from TaskEntity t
        """)
    List<TaskIdExternalIdGradeAndSubject> findAllIdsExternalIdsGradesAndSubjects();

    @EntityGraph(attributePaths = {"images"})
    Optional<TaskEntity> findByExternalIdAndGradeAndSubjectAndSource(String externalId, Long grade, String subject, String source);

    interface TaskIdExternalIdGradeAndSubject {
        Long getId();
        String getExternalId();
        Long getGrade();
        String getSubject();
    }

}
