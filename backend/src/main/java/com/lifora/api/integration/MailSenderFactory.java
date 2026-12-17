package com.lifora.api.integration;

import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import java.util.Properties;

/** Creates a mail sender for a user's SMTP configuration (no credentials are logged). */
public interface MailSenderFactory {
    record MailSettings(String host, int port, String username, String password, String security) {}

    JavaMailSender create(MailSettings settings);

    @Component
    class DefaultMailSenderFactory implements MailSenderFactory {
        @Override
        public JavaMailSender create(MailSettings settings) {
            JavaMailSenderImpl sender = new JavaMailSenderImpl();
            sender.setHost(settings.host());
            sender.setPort(settings.port());
            if (settings.username() != null && !settings.username().isBlank()) {
                sender.setUsername(settings.username());
                sender.setPassword(settings.password());
            }
            sender.setDefaultEncoding("UTF-8");
            Properties props = sender.getJavaMailProperties();
            props.put("mail.transport.protocol", "smtp");
            props.put("mail.smtp.auth", String.valueOf(settings.username() != null && !settings.username().isBlank()));
            String security = settings.security() == null ? "STARTTLS" : settings.security().toUpperCase(java.util.Locale.ROOT);
            if ("STARTTLS".equals(security)) {
                props.put("mail.smtp.starttls.enable", "true");
                props.put("mail.smtp.starttls.required", "true");
            } else if ("SSL".equals(security) || "TLS".equals(security)) {
                props.put("mail.smtp.ssl.enable", "true");
            }
            props.put("mail.smtp.connectiontimeout", "7000");
            props.put("mail.smtp.timeout", "7000");
            props.put("mail.smtp.writetimeout", "7000");
            return sender;
        }
    }
}
