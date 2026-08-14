package com.B0cka.solver.component;

import com.B0cka.common.dto.FipiTaskDto;
import com.B0cka.solver.dto.BatchDto;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;

@Slf4j
@Component
public class BatchMapper {

    public BatchDto toDto(FipiTaskDto taskDto){
        return BatchDto.builder()
                .answer(taskDto.getAnswer())
                .formulation(taskDto.getFormulation())
                .images(taskDto.getImages() != null ? taskDto.getImages() : List.of())
                .questions(taskDto.getQuestions())
                .questionHtml(taskDto.getQuestionHtml())
                .externalId(taskDto.getExternalId())
                .subject(taskDto.getSubject())
                .taskType(taskDto.getTaskType())
                .build();
    }

}
