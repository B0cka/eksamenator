package com.B0cka.common.dto;

import lombok.*;

@Builder
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AnswerCheckDto {
    private String externalId;
    private String answer;

}