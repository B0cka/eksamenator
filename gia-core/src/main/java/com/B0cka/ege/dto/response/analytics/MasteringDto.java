package com.B0cka.ege.dto.response.analytics;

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

    private Long MasteringTasksCount;
    private Long AllTasksCount;
    private Map<Long, Enum> masteringByType;

}
