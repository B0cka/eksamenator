package com.B0cka.ege.component.mapper;

import com.B0cka.common.dto.FipiImageDto;
import com.B0cka.common.dto.FipiTaskDto;
import com.B0cka.ege.dto.response.TaskDto;
import com.B0cka.ege.entity.ImageEntity;
import com.B0cka.ege.entity.TaskEntity;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class TaskDtoMapper {

    public static TaskDto fromEntity(TaskEntity entity) {
        return TaskDto.builder()
                .grade(entity.getGrade())
                .subjectTag(entity.getSubject())
                .id(entity.getExternalId())
                .wording(entity.getFormulation())
                .text(entity.getTaskText())
                .questions(entity.getQuestions())
                .answer(entity.getAnswer())
                .type(entity.getTaskType())
                .solutionHtml(entity.getSolutionHtml())
                .source(entity.getSource())
                .answerType(entity.getAnswerType())
//                .questionHtml(entity.getQuestionHtml())
//                .images(fromEntity(entity.getImages()))
                .build();
    }

    public static FipiTaskDto toFipi(TaskEntity entity) {
        return FipiTaskDto.builder()
                .grade(entity.getGrade())
                .subject(entity.getSubject())
                .externalId(entity.getExternalId())
                .formulation(entity.getFormulation())
                .taskText(entity.getTaskText())
                .questions(entity.getQuestions())
                .answer(entity.getAnswer())
                .taskType(entity.getTaskType())
                .solutionHtml(entity.getSolutionHtml())
                .source(entity.getSource())
                .questionHtml(entity.getQuestionHtml())
                .answerType(entity.getAnswerType())
                .build();
    }

    public static TaskEntity fromFipi(FipiTaskDto dto) {

        TaskEntity task = TaskEntity.builder()
                .grade(dto.getGrade())
                .subject(dto.getSubject())
                .questionHtml(dto.getQuestionHtml())
                .externalId(dto.getExternalId())
                .formulation(dto.getFormulation())
                .taskText(dto.getTaskText())
                .answerType(dto.getAnswerType())
                .questions(dto.getQuestions())
                .answer(dto.getAnswer())
                .taskType(dto.getTaskType())
                .solutionHtml(dto.getSolutionHtml())
                .source(dto.getSource())
                .build();

        if (task.getImages() == null) {
            task.setImages(new ArrayList<>());
        }

        if (dto.getImages() != null && !dto.getImages().isEmpty()) {
            List<ImageEntity> images = imageFromDto(dto.getImages(), task);
            task.getImages().addAll(images);
        }

        return task;
    }

    public static List<ImageEntity> imageFromDto(List<FipiImageDto> imageDtos, TaskEntity task){
        return imageDtos.stream()
                .map(i -> ImageEntity.builder()
                        .kind(i.getKind())
                        .position(i.getPosition())
                        .url(i.getUrl())
                        .task(task)
                        .build())
                .toList();
    }

//    public static List<FipiImageDto> fromEntity(List<ImageEntity> entities){
//
//        return entities.stream()
//                .map(i -> FipiImageDto.builder()
//                        .kind(i.getKind())
//                        .position(i.getPosition())
//                        .url(i.getUrl())
//                        .build())
//                .toList();
//
//    }
}