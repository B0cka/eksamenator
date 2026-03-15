package com.b0cka.serviceInterfase;

import com.b0cka.dto.TaskDto;

import java.util.List;

public interface ParserService {
    List<TaskDto> parseTasks(List<String> urls, String subjectName);
}