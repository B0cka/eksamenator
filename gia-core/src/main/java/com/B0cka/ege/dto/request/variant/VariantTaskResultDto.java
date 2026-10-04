package com.B0cka.ege.dto.request.variant;

import lombok.*;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VariantTaskResultDto {
    private String externalId;
    private Boolean correct;
}