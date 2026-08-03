package com.B0cka.mapper;

import com.B0cka.common.dto.FipiImageDto;
import com.B0cka.common.dto.FipiTaskDto;
import com.B0cka.common.dto.FipiTaskImageDto;
import com.B0cka.dto.FipiMathTaskDto;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class FipiTaskDtoMapper {

    public FipiTaskDto toTaskDto(FipiMathTaskDto taskDto) {

        return FipiTaskDto.builder()
                .grade(taskDto.getGrade())
                .subject(taskDto.getSubject())
                .questionHtml(taskDto.getContentHtml())
                .images(toDto(taskDto.getImages()))
                .externalId(taskDto.getExternalId())
                .formulation(taskDto.getFormulation() == null ? "" : taskDto.getFormulation())
                .taskText("")
                .answerType(taskDto.getAnswerType())
                .questions(taskDto.getOptions() == null ? "" : taskDto.getOptions())
                .answer(null)
                .taskType(taskDto.getTaskType())
                .solutionHtml(null)
                .source(taskDto.getSource())
                .build();
    }

    List<FipiImageDto> toDto(List<FipiTaskImageDto> taskImageDto) {
        return taskImageDto.stream().map(t -> FipiImageDto.builder()
                .kind(t.getKind())
                .url(t.getUrl())
                .position(t.getPosition())
                .build()).toList();

    }

}
