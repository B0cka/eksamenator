package com.b0cka.serviceInterfase;

import com.b0cka.dto.AnswerCheckDto;
import com.b0cka.dto.AnswerCheckedDto;

import java.util.List;

public interface FipiAnswerCheckService {
    List<AnswerCheckedDto> check(List<AnswerCheckDto> answerCheckDtos);

}
