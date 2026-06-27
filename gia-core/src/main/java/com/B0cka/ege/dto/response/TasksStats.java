package com.B0cka.ege.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TasksStats {

    String type;
    Long solved;
    Long notSolved;
    Long sumCount;
    String source;
    String subject;
    Long grade;

}
