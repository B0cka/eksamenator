package com.B0cka.ege.controller;

import com.B0cka.ege.dto.VariantGenerateRequestDto;
import com.B0cka.ege.dto.VariantResponseDto;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/variant")
public class VariantController {

    @PostMapping("/generate")
    public VariantResponseDto createVariant(@RequestBody VariantGenerateRequestDto variantGenerateRequestDto){



    }

}
