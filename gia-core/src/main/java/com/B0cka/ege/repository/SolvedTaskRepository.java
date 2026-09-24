package com.B0cka.ege.repository;

import com.B0cka.ege.entity.SolvedTaskEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import org.springframework.data.domain.Pageable;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

@Repository
public interface SolvedTaskRepository extends JpaRepository<SolvedTaskEntity, Long> {

    @Query("""
        select count(s)
        from SolvedTaskEntity s
        where s.userId = :userId
        and s.myself = false
        and s.mode = com.B0cka.ege.enums.TaskMode.FLOW
        and s.answeredAt >= :fromTime and s.answeredAt < :toTime
    """)
    long countFlowIssuedBetween(@Param("userId") String userId,
                                @Param("fromTime") LocalDateTime fromTime,
                                @Param("toTime") LocalDateTime toTime);

    @Query("""
        select s.taskId as taskId, t.taskType as taskType
        from SolvedTaskEntity s
        join TaskEntity t on t.id = s.taskId
        where s.userId = :userId
        and t.grade = :grade and t.subject = :subject
        and s.myself = false
        and s.mode = com.B0cka.ege.enums.TaskMode.FLOW
        order by s.answeredAt desc, s.id desc
    """)
    List<FlowIssuedTaskProjection> findRecentFlowIssued(
            @Param("userId") String userId, @Param("grade") Long grade,
            @Param("subject") String subject, Pageable pageable);

    @Query("""
        select distinct s.taskId
        from SolvedTaskEntity s
        join TaskEntity t on t.id = s.taskId
        where s.userId = :userId
        and t.grade = :grade and t.subject = :subject
        and s.myself = false
        and s.mode = com.B0cka.ege.enums.TaskMode.FLOW
        and s.answeredAt >= :fromTime
    """)
    Set<Long> findFlowIssuedTaskIdsSince(@Param("userId") String userId,
                                         @Param("grade") Long grade,
                                         @Param("subject") String subject,
                                         @Param("fromTime") LocalDateTime fromTime);


    @Query("""
        select s.taskId
        from SolvedTaskEntity s
        join TaskEntity t on t.id = s.taskId
        where s.userId = :userId
          and t.grade = :grade
          and t.subject = :subject
          and s.myself = false
          and s.mode = com.B0cka.ege.enums.TaskMode.BANK
        """)
    Set<Long> findIssuedTaskIdsByUserIdAndGradeAndSubject(@Param("userId") String userId,
                                                          @Param("grade") Long grade,
                                                          @Param("subject") String subject);

    @Transactional
    @Modifying
    @Query("""
        delete from SolvedTaskEntity s
        where s.id in (
            select s2.id
            from SolvedTaskEntity s2
            join TaskEntity t on t.id = s2.taskId
            where s2.userId = :userId
              and t.grade = :grade
              and t.subject = :subject
              and s2.myself = false
              and s2.mode = com.B0cka.ege.enums.TaskMode.BANK
        )
        """)
    void deleteIssuedTasksByUserIdAndGradeAndSubject(@Param("userId") String userId,
                                                     @Param("grade") Long grade,
                                                     @Param("subject") String subject);

    @Query("""
        select
            s.externalId as externalId,
            s.correct as correct,
            s.answeredAt as answeredAt,
            t.grade as grade,
            t.subject as subject,
            t.taskType as taskType,
            t.source as source
        from SolvedTaskEntity s
        join TaskEntity t on t.id = s.taskId
        where s.userId = :userId
          and s.myself = true
          and s.answeredAt >= :fromTime
          and (:grade is null or t.grade = :grade)
          and (:subject is null or t.subject = :subject)
          and (:source is null or t.source = :source)
        order by s.answeredAt desc
    """)
    java.util.List<SolvedTaskHistoryProjection> findHistory(@Param("userId") String userId,
                                                            @Param("fromTime") LocalDateTime fromTime,
                                                            @Param("grade") Long grade,
                                                            @Param("subject") String subject,
                                                            @Param("source") String source);
}

