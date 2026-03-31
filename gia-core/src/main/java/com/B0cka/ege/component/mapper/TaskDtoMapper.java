package com.B0cka.ege.component.mapper;

import com.B0cka.ege.dto.response.TaskDto;
import com.B0cka.ege.entity.TaskEntity;
import org.springframework.stereotype.Component;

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
                .build();
    }
}