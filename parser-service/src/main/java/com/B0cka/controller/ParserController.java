package com.B0cka.controller;

import com.B0cka.common.dto.FipiTaskDto;
import com.B0cka.common.dto.RequestDto;
import com.B0cka.serviceInterfase.ParserEgeReshService;
import com.B0cka.serviceInterfase.ParserOgeReshService;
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

    private final ParserEgeReshService parserEgeReshService;
    private final ParserOgeReshService parserOgeReshService;

    @PostMapping("ege/rus/resh")
    public List<FipiTaskDto> parseReshuEgeLinks(@RequestBody RequestDto requestDto){
        return parserEgeReshService.parseEgeTasks(requestDto.getLinks(), "rus");
    }

    @PostMapping("oge/rus/resh")
    public List<FipiTaskDto> parseReshuOgeLinks(@RequestBody RequestDto requestDto){
        return parserOgeReshService.parseOgeTasks(requestDto.getLinks(), "rus");
    }

}
