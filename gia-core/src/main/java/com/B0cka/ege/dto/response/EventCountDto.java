package com.B0cka.ege.dto.response;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class EventCountDto {
    private String eventType;
    private Long count;
}