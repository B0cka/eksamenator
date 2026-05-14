package com.B0cka.solver.client;

import com.B0cka.solver.dto.BatchDto;

import java.util.List;

public interface aiClient {

    List<BatchDto> send(String prompt);

}