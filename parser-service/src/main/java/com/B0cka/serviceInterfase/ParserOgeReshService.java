package com.B0cka.serviceInterfase;

import com.B0cka.common.dto.FipiTaskDto;

import java.util.List;

public interface ParserOgeReshService {

    List<FipiTaskDto> parseOgeTasks(List<String> urls, String subjectName);

}
