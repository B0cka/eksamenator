package com.b0cka.dto;

import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TaskDto {

    private Long id;

    private String subject;
    private String externalId;
    private String questionHtml;
    private String answer;
    private String taskType;
    private String solutionHtml;
    private String source;

    @Override
    public String toString() {
        return "TaskEntity{" +
                "id=" + id +
                ", subject='" + subject + '\'' +
                ", externalId='" + externalId + '\'' +
                ", questionHtml='" + questionHtml + '\'' +
                ", answer='" + answer + '\'' +
                ", taskType='" + taskType + '\'' +
                ", solutionHtml='" + solutionHtml + '\'' +
                ", source='" + source + '\'' +
                '}';
    }
}