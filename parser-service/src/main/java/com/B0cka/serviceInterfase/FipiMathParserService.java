package com.B0cka.serviceInterfase;

import com.B0cka.common.dto.FipiLoadRequestDto;
import com.B0cka.common.dto.FipiTaskDto;

import java.util.List;

public interface FipiMathParserService {

    List<FipiTaskDto>loadTasks(FipiLoadRequestDto request);
}