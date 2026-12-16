package com.lifora.api.notification;

import com.lifora.api.config.LiforaProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmailService {
    private final LiforaProperties properties;
    private final ObjectProvider<JavaMailSender> mailSenderProvider;

    public boolean isConfigured() {
        return properties.getMail().isEnabled() && mailSenderProvider.getIfAvailable() != null;
    }

    public boolean send(String to, String subject, String body) {
        if (!isConfigured() || to == null || to.isBlank()) return false;
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(properties.getMail().getFrom());
            message.setTo(to);
            message.setSubject(subject);
            message.setText(body + "\n\n— LIFORA Personal Life OS\nhttps://lifora.oxytumzone.com");
            mailSenderProvider.getObject().send(message);
            return true;
        } catch (Exception e) {
            log.warn("Email delivery failed: {}", e.getClass().getSimpleName());
            return false;
        }
    }
}
