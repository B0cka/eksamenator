package com.B0cka.ege.dto.response;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class VariantHistoryItemDto {

    private Long variantId;
    private Long submissionId;
    private Long grade;
    private String subject;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime submittedAt;

    private Integer total;
    private Integer correct;
    private Integer wrong;
}