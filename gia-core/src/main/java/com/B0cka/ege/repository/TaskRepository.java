package com.B0cka.ege.repository;

import com.B0cka.ege.entity.TaskEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface TaskRepository extends JpaRepository<TaskEntity, Long> {

    @Query("SELECT t.id as id, t.taskType as taskType, t.grade as grade, t.subject as subject FROM TaskEntity t")
    List<TaskIdTypeAndGradeAndSubject> findAllIdsAndTypesAndGradesAndSubject();

    List<TaskEntity> findAllByExternalIdIn(List<String> externalIds);

    interface TaskIdTypeAndGradeAndSubject {
        Long getId();
        String getTaskType();
        Long getGrade();
        String getSubject();
    }

    @Query("""
SELECT t FROM TaskEntity t 
WHERE (t.answer IS NOT NULL AND t.answer <> '')
AND (:subject IS NULL OR t.subject = :subject)
AND (:grade IS NULL OR t.grade = :grade)
AND (:source IS NULL OR t.source = :source)
ORDER BY t.id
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
    ORDER BY t.id
    """)
    List<TaskEntity> findByTaskTypeAndAnswerIsNull(
            @Param("taskType") String taskType,
            org.springframework.data.domain.Pageable pageable);

    @Query("""
        SELECT t FROM TaskEntity t 
        WHERE t.taskType = :taskType
        ORDER BY t.id
        """)
    List<TaskEntity> findByTaskType(
            @Param("taskType") String taskType,
            org.springframework.data.domain.Pageable pageable);

    List<TaskEntity> findByExternalIdIn(List<String> externalIds);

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

    Optional<TaskEntity> findByExternalIdAndGradeAndSubject(String externalId, Long grade, String subject);

    interface TaskIdExternalIdGradeAndSubject {
        Long getId();
        String getExternalId();
        Long getGrade();
        String getSubject();
    }

}
