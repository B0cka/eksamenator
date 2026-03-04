package com.B0cka.ege.dto;

import jakarta.validation.constraints.Email;
import lombok.Data;

@Data
public class ConUserDto {

    @Email
    private String email;
    private String login;
    private String password;
}
