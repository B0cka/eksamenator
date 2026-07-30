package com.B0cka.common.dto;

import lombok.*;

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