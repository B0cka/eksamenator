package com.B0cka.serviceInterfase;

import com.B0cka.common.dto.FipiLoadRequestDto;
import com.B0cka.common.dto.FipiTaskDto;

import java.util.List;

/**
 * Интерфейс парсера заданий по РУССКОМУ ЯЗЫКУ из банка ФИПИ.
 */
public interface FipiRussianParserService {

    List<FipiTaskDto> loadTasks(FipiLoadRequestDto request);
}
