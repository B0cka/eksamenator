package com.B0cka.ege.service.impl;

import com.B0cka.ege.dto.TaskDto;
import com.B0cka.ege.dto.VariantGenerateRequestDto;
import com.B0cka.ege.dto.VariantResponseDto;
import com.B0cka.ege.entity.TaskEntity;
import com.B0cka.ege.entity.VariantEntity;
import com.B0cka.ege.repository.TaskRepository;
import com.B0cka.ege.repository.VariantRepository;
import com.B0cka.ege.service.TaskService;
import com.B0cka.ege.service.VariantService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class VariantServiceImpl implements VariantService {

    private final TaskService taskService;
    private final TaskRepository taskRepository;
    private final VariantRepository variantRepository;

    @Override
    public VariantResponseDto createVariant(VariantGenerateRequestDto request) {

        List<TaskDto> resultTasks = new ArrayList<>();
        List<String> externalIds = new ArrayList<>();

        for (var variantTaskRequestDto : request.getTasks()) {
            List<TaskDto> generated = taskService.pickTasksForVariant(
                    request.getGrade(),
                    variantTaskRequestDto.getTaskType(),
                    variantTaskRequestDto.getCount(),
                    request.getSubject()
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
                        .taskEntities(entities)
                        .build()
        );

        return VariantResponseDto.builder()
                .id(variant.getId())
                .taskDtos(resultTasks)
                .build();
    }
}