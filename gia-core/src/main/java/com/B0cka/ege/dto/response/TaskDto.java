
package com.B0cka.ege.dto.response;

import com.B0cka.common.dto.FipiAnswerType;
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
    private FipiAnswerType answerType;
}