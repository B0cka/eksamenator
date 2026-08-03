package com.B0cka.controller;

import com.B0cka.common.dto.AnswerCheckDto;
import com.B0cka.common.dto.AnswerCheckedDto;
import com.B0cka.common.dto.FipiLoadRequestDto;
import com.B0cka.common.dto.FipiTaskDto;
import com.B0cka.serviceInterfase.FipiAnswerCheckService;
import com.B0cka.serviceInterfase.FipiMathParserService;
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
    private final FipiMathParserService mathParserService;

    @PostMapping("/load/{subject}")
    public List<FipiTaskDto> loadFipi(@RequestBody FipiLoadRequestDto request, @PathVariable String subject) {

        log.info(">>> FIPI-{} load: projectUrl={}, startPage={}, maxPages={}", subject.toUpperCase(),
                request.getProjectUrl(), request.getStartPage(), request.getMaxPages());

        return switch (subject) {
            case "rus" -> fipiParserService.loadTasks(request);
            case "math" -> mathParserService.loadTasks(request);
            default -> List.of();
        };

    }

    @PostMapping("/verifacate/{subject}")
    public List<AnswerCheckedDto> check(@RequestBody List<AnswerCheckDto> answerCheckDtos, @PathVariable String subject){
        log.info(">>> FIPI Check Request: size={}, raw={}",
                answerCheckDtos != null ? answerCheckDtos.size() : 0,
                answerCheckDtos);
        return answerCheckService.check(answerCheckDtos, subject);
    }
}