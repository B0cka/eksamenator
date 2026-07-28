package com.B0cka.ege.dto.response.analytics;

import com.B0cka.ege.enums.MasteryStatusEnum;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MasteringDto {

    private Long masteringTasksCount;
    private Long allTasksCount;
    private Map<String, String> masteringByType;

}
