package com.B0cka.serviceInterfase;

import com.B0cka.dto.TaskDto;

import java.util.List;

public interface ParserOgeReshService {

    List<TaskDto> parseOgeTasks(List<String> urls, String subjectName);

}
