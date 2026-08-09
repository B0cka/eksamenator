package com.B0cka.controller;

import com.B0cka.common.dto.AnswerCheckDto;
import com.B0cka.common.dto.AnswerCheckedDto;
import com.B0cka.common.dto.FipiLoadRequestDto;
import com.B0cka.common.dto.FipiTaskDto;
import com.B0cka.serviceInterfase.FipiAnswerCheckService;
import com.B0cka.serviceInterfase.FipiParserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/parser/fipi")
@RequiredArgsConstructor
@Slf4j
public class FipiController {

    private final FipiParserService fipiParserService;
    private final FipiAnswerCheckService answerCheckService;

    @PostMapping("/load")
    public List<FipiTaskDto> loadFipi(@RequestBody FipiLoadRequestDto request) {
        return fipiParserService.loadTasks(request);
    }

    @PostMapping("/verifacate/{subject}")
    public List<AnswerCheckedDto> check(@RequestBody List<AnswerCheckDto> answerCheckDtos, @PathVariable String subject){
        log.info(">>> FIPI Check Request: size={}, raw={}",
                answerCheckDtos != null ? answerCheckDtos.size() : 0,
                answerCheckDtos);
        return answerCheckService.check(answerCheckDtos);
    }
}