package com.B0cka.ege.component;

import com.B0cka.ege.dto.TaskDto;
import com.B0cka.ege.entity.TaskEntity;
import org.springframework.stereotype.Component;

@Component
public class TaskDtoMapper {

    public static TaskDto fromEntity(TaskEntity entity) {
        return TaskDto.builder()
                .id(entity.getId())
                .subject(entity.getSubject())
                .tag(entity.getExternalId())
                .text(entity.getQuestionHtml())
                .correct(entity.getAnswer())
                .type(entity.getTaskType())
                .solution(entity.getSolutionHtml())
                .build();
    }

}
