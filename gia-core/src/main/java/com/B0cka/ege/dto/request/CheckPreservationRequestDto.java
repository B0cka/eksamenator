package com.B0cka.ege.dto.request;

import lombok.Data;

@Data
public class CheckPreservationRequestDto {

    private String subject;
    private Long grade;
    private String type;
    private String externalId;
    private String source;
    private boolean right;
    private String userAnswer;

}
