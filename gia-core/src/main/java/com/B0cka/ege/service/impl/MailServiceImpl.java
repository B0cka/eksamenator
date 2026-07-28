package com.B0cka.ege.service.impl;

import com.B0cka.ege.dto.request.user.EmailRequest;
import com.B0cka.ege.service.MailService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

@Service
@RequiredArgsConstructor
@Slf4j
public class MailServiceImpl implements MailService {

    private final WebClient webClient;

    @Value("${mail.service.url}")
    private String mailServiceUrl;

    @Async
    public void sendEmail(EmailRequest request) {

        webClient.post()
                .uri(mailServiceUrl + "/api/mail/send")
                .bodyValue(request)
                .retrieve()
                .bodyToMono(String.class)
                .doOnError(error -> log.error("Mail send failed", error))
                .subscribe();
    }
}