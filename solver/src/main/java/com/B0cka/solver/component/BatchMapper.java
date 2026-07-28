package com.B0cka.solver.component;

import com.B0cka.solver.dto.BatchDto;
import com.B0cka.solver.dto.TaskDto;
import org.springframework.stereotype.Component;

@Component
public class BatchMapper {

    public BatchDto toDto(TaskDto taskDto){
        return BatchDto.builder()
                .answer(taskDto.getAnswer())
                .formulation(taskDto.getFormulation())
                .questions(taskDto.getQuestions())
                .externalId(taskDto.getExternalId())
                .taskType(taskDto.getTaskType())
                .build();
    }

}
