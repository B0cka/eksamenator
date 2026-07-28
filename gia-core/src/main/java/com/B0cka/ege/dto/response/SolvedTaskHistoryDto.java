package com.B0cka.ege.dto.response;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.*;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SolvedTaskHistoryDto {

    private String externalId;
    private Boolean right;
    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
    private LocalDateTime answeredAt;

    private Long grade;
    private String subject;
    private String taskType;
    private String source;
}