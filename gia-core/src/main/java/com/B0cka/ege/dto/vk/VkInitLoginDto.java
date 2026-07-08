package com.B0cka.ege.dto.vk;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VkInitLoginDto {

    private String state;
    private String codeChallenge;
}
