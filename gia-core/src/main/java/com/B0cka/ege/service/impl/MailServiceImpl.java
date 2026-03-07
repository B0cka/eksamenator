package com.B0cka.ege.service.impl;

import com.B0cka.ege.dto.EmailRequest;
import com.B0cka.ege.service.MailService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

@Service
@RequiredArgsConstructor
public class MailServiceImpl implements MailService {

    private final WebClient webClient;

    @Value("${mail.service.url}")
    private String mailServiceUrl;

    @Override
    public void sendEmail(EmailRequest request) {

        webClient.post()
                .uri(mailServiceUrl + "/api/mail/send")
                .bodyValue(request)
                .retrieve()
                .bodyToMono(String.class)
                .block();
    }
}