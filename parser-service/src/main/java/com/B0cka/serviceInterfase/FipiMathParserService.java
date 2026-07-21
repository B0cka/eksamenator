package com.B0cka.serviceInterfase;

import com.B0cka.dto.FipiLoadRequestDto;
import com.B0cka.dto.FipiMathTaskDto;

import java.util.List;

public interface FipiMathParserService {

    List<FipiMathTaskDto> loadTasks(FipiLoadRequestDto request);
}