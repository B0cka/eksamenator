package com.B0cka.serviceInterfase;

import com.B0cka.dto.FipiLoadRequestDto;
import com.B0cka.dto.TaskDto;

import java.util.List;

public interface FipiParserService {

    List<TaskDto> loadTasks(FipiLoadRequestDto request);
}