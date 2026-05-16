package com.b0cka.controller;

import com.b0cka.dto.AnswerCheckDto;
import com.b0cka.dto.AnswerCheckedDto;
import com.b0cka.dto.FipiLoadRequestDto;
import com.b0cka.dto.TaskDto;
import com.b0cka.serviceInterfase.FipiAnswerCheckService;
import com.b0cka.serviceInterfase.FipiParserService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/parser/fipi")
@RequiredArgsConstructor
public class FipiController {

    private final FipiParserService fipiParserService;
    private final FipiAnswerCheckService answerCheckService;

    @PostMapping("/load")
    public List<TaskDto> loadFipi(@RequestBody FipiLoadRequestDto request) {
        return fipiParserService.loadTasks(request);
    }

    @PostMapping("/verifacate")
    public List<AnswerCheckedDto> check(@RequestBody List<AnswerCheckDto> answerCheckDtos){
        return answerCheckService.check(answerCheckDtos);
    }
}