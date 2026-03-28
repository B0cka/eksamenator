package com.b0cka.serviceInterfase;

import com.b0cka.dto.TaskDto;

import java.util.List;

public interface ParserEgeReshService {
    List<TaskDto> parseEgeTasks(List<String> urls, String subjectName);
}