package com.B0cka.serviceInterfase;

import com.B0cka.dto.AnswerCheckDto;
import com.B0cka.dto.AnswerCheckedDto;

import java.util.List;

public interface FipiAnswerCheckService {
    List<AnswerCheckedDto> check(List<AnswerCheckDto> answerCheckDtos);

}
