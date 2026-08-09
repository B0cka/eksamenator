package com.B0cka.serviceInterfase;

import com.B0cka.common.dto.FipiLoadRequestDto;
import com.B0cka.dto.FipiMathTaskDto;

import java.util.List;

public interface FipiMathParserService {

    List<FipiMathTaskDto> loadTasks(FipiLoadRequestDto request);
}