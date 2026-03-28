package com.B0cka.ege.repository;

import com.B0cka.ege.entity.TaskEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface TaskRepository extends JpaRepository<TaskEntity, Long> {

    @Query("SELECT t.id as id, t.taskType as taskType FROM TaskEntity t")
    List<TaskIdTypeAndGrade> findAllIdsAndTypesAndGrades();

    Optional<TaskEntity> findByExternalIdAndGrade(String externalId, Long grade);

    @Query("select t.externalId from TaskEntity t")
    List<String> findAllExternalIds();

    List<TaskEntity> findAllByExternalIdIn(List<String> externalIds);

    interface TaskIdTypeAndGrade {
        Long getId();
        String getTaskType();
        Long getGrade();
    }

    @Query("""
        select t.id
        from TaskEntity t
        where t.taskType = :type
        """)
    List<Long> findIdsByTaskType(@Param("type") String type);


    @Query("""
            select t.id
            from TaskEntity t
            where t.grade = :grade and t.taskType = :type
            """)
    List<Long> findIdsByGradeAndTaskType(@Param("grade") Long grade, @Param("type") String type);
}
