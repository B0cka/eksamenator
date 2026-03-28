package com.b0cka.serviceInterfase;

import com.b0cka.dto.TaskDto;

import java.util.List;

public interface ParserOgeReshService {

    List<TaskDto> parseOgeTasks(List<String> urls, String subjectName);

}
