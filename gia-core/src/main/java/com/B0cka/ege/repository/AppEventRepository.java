package com.B0cka.ege.repository;

import com.B0cka.ege.entity.AppEventEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface AppEventRepository extends JpaRepository<AppEventEntity, Long> {

    boolean existsByUserIdAndEventTypeAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(
            String userId, String eventType, LocalDateTime from, LocalDateTime to);

    @Query("""
        select e
        from AppEventEntity e
        where e.createdAt >= :fromTime
        and (:grade is null or e.grade = :grade)
        and (:subject is null or e.subject = :subject)
        order by e.createdAt desc
    """)
    List<AppEventEntity> findEvents(
            @Param("fromTime") LocalDateTime fromTime,
            @Param("grade") Long grade,
            @Param("subject") String subject
    );
}