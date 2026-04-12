package com.b0cka.dto;

import lombok.Data;

@Data
public class FipiLoadRequestDto {

    private Long grade;
    private String subject;
    private String projectUrl;
    private Integer maxPages;
    private Integer startPage;
}