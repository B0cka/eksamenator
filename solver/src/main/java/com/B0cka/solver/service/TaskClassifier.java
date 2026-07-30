package com.B0cka.solver.service;

import com.B0cka.common.dto.FipiTaskDto;

import java.util.List;

public interface TaskClassifier {

    List<FipiTaskDto> classifier(List<FipiTaskDto> tasks);



}
