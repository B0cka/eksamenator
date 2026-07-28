package com.B0cka.controller;

import com.B0cka.common.dto.AnswerCheckDto;
import com.B0cka.common.dto.AnswerCheckedDto;
import com.B0cka.common.dto.FipiLoadRequestDto;
import com.B0cka.dto.FipiMathTaskDto;
import com.B0cka.serviceInterfase.FipiMathParserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/parser/fipi/math")
@RequiredArgsConstructor
@Slf4j
public class FipiMathController {

    private final FipiMathParserService mathParserService;

    @PostMapping("/load")
    public List<FipiMathTaskDto> loadMath(@RequestBody FipiLoadRequestDto request) {
        log.info(">>> FIPI-MATH load: projectUrl={}, startPage={}, maxPages={}",
                request.getProjectUrl(), request.getStartPage(), request.getMaxPages());
        return mathParserService.loadTasks(request);
    }

    /**
     * TODO ЗАГЛУШКА: проверка ответов по математике.
     *
     * Существующий FipiAnswerCheckServiceImpl прибит гвоздями к proj русского
     * языка (константа FIPI_URL). Сама механика (filters_request + qid,
     * checkform{externalId}, кнопка .answer-button, статус .task-status)
     * для математики та же — нужно лишь:
     *  1) вынести URL проекта в параметр запроса/конфига
     *     (математика: proj=AC437B34557F88EA4115D2F374B0A07B);
     *  2) либо параметризовать существующий сервис, либо поднять второй
     *     бин с математическим URL.
     */
    @PostMapping("/verifacate")
    public List<AnswerCheckedDto> check(@RequestBody List<AnswerCheckDto> answerCheckDtos) {
        throw new ResponseStatusException(HttpStatus.NOT_IMPLEMENTED,
                "Проверка ответов по математике ещё не подключена: " +
                        "параметризуйте FipiAnswerCheckServiceImpl URL-ом проекта математики");
    }
}