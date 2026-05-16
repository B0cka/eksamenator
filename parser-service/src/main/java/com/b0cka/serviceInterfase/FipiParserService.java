package com.b0cka.serviceInterfase;

import com.b0cka.dto.AnswerCheckDto;
import com.b0cka.dto.AnswerCheckedDto;
import com.b0cka.dto.FipiLoadRequestDto;
import com.b0cka.dto.TaskDto;

import java.util.List;

public interface FipiParserService {

    List<TaskDto> loadTasks(FipiLoadRequestDto request);
}