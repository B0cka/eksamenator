
package com.B0cka.ege.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class TaskDto {
    private Long id;
    private String subject;
    private String tag;
    private String text;
    private String correct;
    private String type;
    private String solution;
}