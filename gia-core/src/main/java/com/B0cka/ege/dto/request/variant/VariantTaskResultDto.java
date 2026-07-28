package com.B0cka.ege.dto.request.variant;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class VariantTaskResultDto {

    private String externalId;
    private Boolean correct;
}