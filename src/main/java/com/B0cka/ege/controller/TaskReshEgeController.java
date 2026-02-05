package com.B0cka.ege.controller;

import com.B0cka.ege.service.AdminServiceLink;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/ege")
@RequiredArgsConstructor
@Slf4j
public class TaskReshEgeController {

    private final AdminServiceLink adminServiceLink;


}