package com.B0cka.ege.dto.response;

import com.B0cka.ege.dto.request.variant.VariantTaskResultDto;
import lombok.*;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VariantResultDto {
    private Long variantId;
    private Long submissionId;
    private Integer total;
    private Integer correct;
    private Integer wrong;
    private List<VariantTaskResultDto> tasks;
}