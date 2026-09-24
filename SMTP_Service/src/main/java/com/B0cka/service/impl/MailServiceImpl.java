package com.B0cka.service.impl;

import com.B0cka.service.MailService;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import java.nio.charset.StandardCharsets;

@Service
@RequiredArgsConstructor
@Slf4j
public class MailServiceImpl implements MailService {

    private final JavaMailSender mailSender;

    @Value("${mail.from:noreply@eksamenator.ru}")
    private String from;

    @Override
    public void sendSimpleMessage(String to, String subject, String link) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");

            String html = new String(
                    new ClassPathResource("htmls/verify.html")
                            .getInputStream()
                            .readAllBytes(),
                    StandardCharsets.UTF_8
            );

            html = html.replace("{{LINK}}", link);

            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(html, true);
            helper.setFrom(from);

            mailSender.send(message);

            log.info("HTML письмо отправлено на {}", to);

        } catch (Exception e) {
            throw new RuntimeException("Ошибка отправки письма", e);
        }
    }
}