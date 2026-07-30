package com.B0cka.ege.dto.vk;

import com.B0cka.ege.entity.VkUserInfo;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class VkUserInfoResponse {
    private VkUserInfo user;
}