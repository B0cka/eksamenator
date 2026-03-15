package com.b0cka.controller;

import com.b0cka.dto.RequestDto;
import com.b0cka.dto.TaskDto;
import com.b0cka.serviceInterfase.ParserService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("parser/")
@RequiredArgsConstructor
public class ParserController {

    private final ParserService parserService;

    @PostMapping("ege/rus/resh")
    public List<TaskDto> parseReshuLinks(@RequestBody RequestDto requestDto){
        return parserService.parseTasks(requestDto.getLinks(), "rus");
    }

}
