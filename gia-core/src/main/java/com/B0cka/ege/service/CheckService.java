package com.B0cka.ege.service;

import com.B0cka.ege.dto.request.CheckPreservationRequestDto;
import com.B0cka.ege.dto.response.SolvedTaskHistoryDto;

import java.util.List;

public interface CheckService {

    void saveProgress(CheckPreservationRequestDto checkPreservationRequestDto);

    List<SolvedTaskHistoryDto> getHistory(Long grade, String subject, String source, Integer hours);

}
