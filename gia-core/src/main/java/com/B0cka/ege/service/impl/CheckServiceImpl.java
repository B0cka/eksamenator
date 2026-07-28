package com.B0cka.ege.service.impl;

import com.B0cka.ege.component.cache.TaskExternalIdCache;
import com.B0cka.ege.dto.request.CheckPreservationRequestDto;
import com.B0cka.ege.dto.response.SolvedTaskHistoryDto;
import com.B0cka.ege.entity.SolvedTaskEntity;
import com.B0cka.ege.ex.NotFoundException;
import com.B0cka.ege.repository.SolvedTaskRepository;
import com.B0cka.ege.service.CheckService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CheckServiceImpl implements CheckService {

    private final SolvedTaskRepository solvedTaskRepository;
    private final TaskExternalIdCache taskExternalIdCache;

    @Override
    public void saveProgress(CheckPreservationRequestDto dto) {
        Long taskId = taskExternalIdCache.getTaskId(dto.getGrade(), dto.getSubject(), dto.getExternalId());

        if (taskId == null) {
            throw new NotFoundException("Задача не найдена");
        }

        solvedTaskRepository.save(
                SolvedTaskEntity.builder()
                        .userAnswer(dto.getUserAnswer())
                        .userId(getCurrentUserId())
                        .taskId(taskId)
                        .externalId(dto.getExternalId())
                        .myself(true)
                        .correct(dto.isRight())
                        .answeredAt(LocalDateTime.now())
                        .build()
        );
    }

    @Override
    public List<SolvedTaskHistoryDto> getHistory(Long grade, String subject, String source, Integer hours) {
        String userId = getCurrentUserId();

        int safeHours = (hours == null || hours <= 0) ? 2 : hours;

        LocalDateTime fromTime = LocalDateTime.now().minusHours(safeHours);

        return solvedTaskRepository.findHistory(userId, fromTime, grade, subject, source)
                .stream()
                .map(p -> SolvedTaskHistoryDto.builder()
                        .externalId(p.getExternalId())
                        .right(p.getCorrect())
                        .answeredAt(p.getAnsweredAt())
                        .grade(p.getGrade())
                        .subject(p.getSubject())
                        .taskType(p.getTaskType())
                        .source(p.getSource())
                        .build())
                .toList();
    }

    private String getCurrentUserId() {
        return (String) SecurityContextHolder
                .getContext()
                .getAuthentication()
                .getPrincipal();
    }
}