package com.B0cka.common.dto;

import lombok.*;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ImageTransferDto {

    private String fileName;
    private FipiImageKind kind;
    private Integer position;
    private String base64;
}