package com.B0cka.ege.dto.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FipiLoadRequestDto {

    private Long grade;
    private String subject;
    private String projectUrl;
    private Integer maxPages;
    private Integer startPage;
}