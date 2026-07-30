package com.B0cka.common.dto;

import lombok.*;

@Builder
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AnswerCheckedDto {
    private String externalId;
    private String answer;
    private boolean right;
}