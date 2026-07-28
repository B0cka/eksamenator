package com.B0cka.ege.service;

import com.B0cka.common.dto.EmailRequest;

public interface MailService {

    void sendEmail(EmailRequest emailRequest);

}
