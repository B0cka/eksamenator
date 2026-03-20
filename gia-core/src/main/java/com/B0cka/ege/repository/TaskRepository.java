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

    boolean existsByExternalId(String externalId);

    @Query("SELECT t.id as id, t.taskType as taskType FROM TaskEntity t")
    List<TaskIdAndType> findAllIdsAndTypes();

    Optional<TaskEntity> findByExternalId(String externalId);

    @Query("select t.externalId from TaskEntity t")
    List<String> findAllExternalIds();

    List<TaskEntity> findAllByExternalIdIn(List<String> externalIds);

    interface TaskIdAndType {
        Long getId();
        String getTaskType();
    }

    @Query("""
        select t.id
        from TaskEntity t
        where t.taskType = :type
        """)
    List<Long> findIdsByTaskType(@Param("type") String type);
}
