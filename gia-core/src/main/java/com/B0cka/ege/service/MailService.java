package com.B0cka.ege.service;

import com.B0cka.ege.dto.request.user.EmailRequest;

public interface MailService {

    void sendEmail(EmailRequest emailRequest);

}
