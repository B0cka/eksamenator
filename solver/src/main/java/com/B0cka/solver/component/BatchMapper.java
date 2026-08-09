package com.B0cka.solver.component;

import com.B0cka.common.dto.FipiTaskDto;
import com.B0cka.solver.dto.BatchDto;
import org.springframework.stereotype.Component;

@Component
public class BatchMapper {

    public BatchDto toDto(FipiTaskDto taskDto){
        return BatchDto.builder()
                .answer(taskDto.getAnswer())
                .formulation(taskDto.getFormulation())
                .questions(taskDto.getQuestions())
                .externalId(taskDto.getExternalId())
                .subject(taskDto.getSubject())
                .taskType(taskDto.getTaskType())
                .build();
    }

}
