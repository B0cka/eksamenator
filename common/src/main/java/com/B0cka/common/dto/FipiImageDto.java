package com.B0cka.common.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FipiImageDto {

    private FipiImageKind kind;
    private String url;
    private int position;
}