package com.B0cka.ege.service;

import com.B0cka.ege.dto.response.AuthResponseDtoWithDetails;
import com.B0cka.ege.entity.VkUserInfo;

public interface VkAuthService {

    AuthResponseDtoWithDetails register(VkUserInfo vkUserInfo);

}
