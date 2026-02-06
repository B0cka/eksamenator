package com.B0cka.ege.repository;

import com.B0cka.ege.entity.TaskEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface TaskRepository extends JpaRepository<TaskEntity, Long> {

    boolean existsByExternalId(String externalId);

    @Query("SELECT t.id as id, t.taskType as taskType FROM TaskEntity t")
    List<TaskIdAndType> findAllIdsAndTypes();

    interface TaskIdAndType {
        Long getId();
        String getTaskType();
    }
}
