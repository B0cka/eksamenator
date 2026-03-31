
package com.B0cka.ege.dto.response;

import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TaskDto {

    private Long grade;
    private String subjectTag;
    private String id;
    private String wording;
    private String text;
    private String questions;
    private String answer;
    private String type;
    private String solutionHtml;
    private String source;
}