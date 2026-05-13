package com.B0cka.solver.client;

import com.B0cka.solver.dto.BatchDto;

import java.util.List;

public interface FipiClient {

    List<BatchDto> verificationOfAnswers(List<BatchDto> batchDtos);

}
