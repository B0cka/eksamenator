package com.B0cka.ege.service.impl;

import com.B0cka.ege.aspect.TrackEvent;
import com.B0cka.ege.component.mapper.TaskDtoMapper;
import com.B0cka.ege.dto.request.variant.VariantGenerateRequestDto;
import com.B0cka.ege.dto.request.variant.VariantSubmitRequestDto;
import com.B0cka.ege.dto.request.variant.VariantTaskResultDto;
import com.B0cka.ege.dto.request.variant.VariantTaskSubmitDto;
import com.B0cka.ege.dto.response.TaskDto;
import com.B0cka.ege.dto.response.VariantHistoryItemDto;
import com.B0cka.ege.dto.response.VariantResponseDto;
import com.B0cka.ege.dto.response.VariantResultDto;
import com.B0cka.ege.entity.TaskEntity;
import com.B0cka.ege.entity.VariantAnswerEntity;
import com.B0cka.ege.entity.VariantEntity;
import com.B0cka.ege.entity.VariantSubmissionEntity;
import com.B0cka.ege.enums.AppEventType;
import com.B0cka.ege.ex.NotFoundException;
import com.B0cka.ege.repository.TaskRepository;
import com.B0cka.ege.repository.VariantAnswerRepository;
import com.B0cka.ege.repository.VariantRepository;
import com.B0cka.ege.repository.VariantSubmissionRepository;
import com.B0cka.ege.service.TaskService;
import com.B0cka.ege.service.VariantService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class VariantServiceImpl implements VariantService {

    private final TaskService taskService;
    private final TaskRepository taskRepository;
    private final VariantRepository variantRepository;
    private final VariantSubmissionRepository variantSubmissionRepository;
    private final VariantAnswerRepository variantAnswerRepository;

    @TrackEvent(
            value = AppEventType.VARIANT_GENERATE,
            gradeParam = "request.grade",
            subjectParam = "request.subject"
    )
    @Override
    public VariantResponseDto createVariant(VariantGenerateRequestDto request) {
        List<TaskDto> resultTasks = new ArrayList<>();
        List<String> externalIds = new ArrayList<>();

        for (var variantTaskRequestDto : request.getTasks()) {
            List<TaskDto> generated = taskService.pickTasksForVariant(
                    request.getGrade(),
                    variantTaskRequestDto.getTaskType(),
                    variantTaskRequestDto.getCount(),
                    request.getSubject(),
                    request.getSource()
            );

            for (TaskDto dto : generated) {
                if (!externalIds.contains(dto.getId())) {
                    resultTasks.add(dto);
                    externalIds.add(dto.getId());
                }
            }
        }

        List<TaskEntity> entities = taskRepository.findAllByExternalIdIn(externalIds);

        VariantEntity variant = variantRepository.save(
                VariantEntity.builder()
                        .grade(request.getGrade())
                        .subject(request.getSubject())
                        .taskEntities(new LinkedHashSet<>(entities))
                        .build()
        );

        return VariantResponseDto.builder()
                .id(variant.getId())
                .taskDtos(resultTasks)
                .build();
    }

    @Override
    public VariantResponseDto getVariantById(Long variantId) {
        VariantEntity variant = variantRepository.findByIdWithTasks(variantId)
                .orElseThrow(() -> new NotFoundException("Вариант не найден"));
        List<TaskDto> tasks = variant.getTaskEntities().stream()
                .map(TaskDtoMapper::fromEntity)
                .toList();
        return VariantResponseDto.builder()
                .id(variant.getId())
                .taskDtos(tasks)
                .build();
    }

    @TrackEvent(AppEventType.VARIANT_SUBMIT)
    @Override
    public VariantResultDto submitVariant(VariantSubmitRequestDto request) {
        VariantEntity variant = variantRepository.findById(request.getVariantId())
                .orElseThrow(() -> new NotFoundException("Вариант не найден"));

        VariantSubmissionEntity submission = variantSubmissionRepository.save(
                VariantSubmissionEntity.builder()
                        .variantId(variant.getId())
                        .userId(getCurrentUserId())
                        .submittedAt(LocalDateTime.now())
                        .build()
        );

        List<String> externalIds = request.getTasks().stream()
                .map(VariantTaskSubmitDto::getExternalId)
                .toList();

        List<TaskEntity> taskEntities = taskRepository.findAllByExternalIdIn(externalIds);

        java.util.Map<String, TaskEntity> taskMap = taskEntities.stream()
                .collect(java.util.stream.Collectors.toMap(
                        TaskEntity::getExternalId,
                        t -> t
                ));

        List<VariantAnswerEntity> answers = request.getTasks().stream()
                .map(t -> {
                    TaskEntity task = taskMap.get(t.getExternalId());

                    if (task == null) {
                        throw new NotFoundException("Задача с externalId=" + t.getExternalId() + " не найдена");
                    }

                    boolean correct = normalizeAnswer(t.getUserAnswer())
                            .equals(normalizeAnswer(task.getAnswer()));

                    return VariantAnswerEntity.builder()
                            .taskId(task.getId())
                            .userAnswer(t.getUserAnswer())
                            .submissionId(submission.getId())
                            .externalId(t.getExternalId())
                            .correct(correct)
                            .build();
                })
                .toList();

        variantAnswerRepository.saveAll(answers);

        int total = answers.size();
        int correctCount = (int) answers.stream()
                .filter(a -> Boolean.TRUE.equals(a.getCorrect()))
                .count();
        int wrong = total - correctCount;

        return VariantResultDto.builder()
                .variantId(variant.getId())
                .submissionId(submission.getId())
                .total(total)
                .correct(correctCount)
                .wrong(wrong)
                .tasks(answers.stream()
                        .map(a -> VariantTaskResultDto.builder()
                                .externalId(a.getExternalId())
                                .correct(a.getCorrect())
                                .build())
                        .toList())
                .build();
    }

    private String normalizeAnswer(String value) {
        if (value == null) return "";
        return value.trim().toLowerCase().replaceAll("\\s+", "");
    }
    @Override
    public VariantResultDto getVariantResult(Long submissionId) {
        VariantSubmissionEntity submission = variantSubmissionRepository.findById(submissionId)
                .orElseThrow(() -> new NotFoundException("Результат варианта не найден"));

        List<VariantAnswerEntity> answers = variantAnswerRepository.findAllBySubmissionId(submissionId);

        int total = answers.size();
        int correct = (int) answers.stream()
                .filter(a -> Boolean.TRUE.equals(a.getCorrect()))
                .count();
        int wrong = total - correct;

        return VariantResultDto.builder()
                .variantId(submission.getVariantId())
                .submissionId(submission.getId())
                .total(total)
                .correct(correct)
                .wrong(wrong)
                .tasks(answers.stream()
                        .map(a -> VariantTaskResultDto.builder()
                                .externalId(a.getExternalId())
                                .correct(a.getCorrect())
                                .build())
                        .toList())
                .build();
    }

    @Override
    public List<VariantHistoryItemDto> getVariantHistory(Long grade, String subject, Integer hours) {
        String userId = getCurrentUserId();

        int safeHours = (hours == null || hours <= 0) ? 24 : hours;
        LocalDateTime fromTime = LocalDateTime.now().minusHours(safeHours);

        List<VariantSubmissionEntity> submissions = variantSubmissionRepository.findAllByUserId(userId);

        return submissions.stream()
                .filter(s -> s.getSubmittedAt() != null && s.getSubmittedAt().isAfter(fromTime))
                .map(submission -> {
                    VariantEntity variant = variantRepository.findById(submission.getVariantId())
                            .orElse(null);

                    if (variant == null) return null;

                    if (grade != null && !grade.equals(variant.getGrade())) return null;
                    if (subject != null && !subject.equals(variant.getSubject())) return null;

                    List<VariantAnswerEntity> answers = variantAnswerRepository.findAllBySubmissionId(submission.getId());

                    int total = answers.size();
                    int correct = (int) answers.stream()
                            .filter(a -> Boolean.TRUE.equals(a.getCorrect()))
                            .count();
                    int wrong = total - correct;

                    return VariantHistoryItemDto.builder()
                            .variantId(variant.getId())
                            .submissionId(submission.getId())
                            .grade(variant.getGrade())
                            .subject(variant.getSubject())
                            .submittedAt(submission.getSubmittedAt())
                            .total(total)
                            .correct(correct)
                            .wrong(wrong)
                            .build();
                })
                .filter(java.util.Objects::nonNull)
                .toList();
    }

    private String getCurrentUserId() {
        return (String) SecurityContextHolder
                .getContext()
                .getAuthentication()
                .getPrincipal();
    }
}