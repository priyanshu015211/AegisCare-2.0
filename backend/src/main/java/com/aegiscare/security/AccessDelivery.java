package com.aegiscare.security;

import com.aegiscare.config.DeploymentPolicy;
import jakarta.mail.internet.InternetAddress;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.UUID;

/** The only outbound channel is for staff identity. No patient data enters this service. */
@Service
public class AccessDelivery {
    private final Environment env;
    private final boolean hosted;

    public AccessDelivery(Environment env) {
        this.env = env;
        hosted = DeploymentPolicy.hosted(env);
    }

    public void send(String recipient, String code, boolean reset) {
        String title = reset ? "Reset your AegisCare staff password" : "Set up AegisCare staff access";
        String text = """
                Open your usual AegisCare staff sign-in page and choose Use a setup or reset code.
                Paste the following private code within 20 minutes.

                %s

                Never share this code. If you did not expect this message, contact your clinic administrator.
                """.formatted(code);
        try {
            new InternetAddress(recipient, true).validate();
            if (!hosted) {
                Path mailbox = Files.createDirectories(Path.of("data", "mailbox"));
                Files.writeString(mailbox.resolve(UUID.randomUUID() + ".txt"),
                        recipient + "\n" + title + "\n" + text, StandardOpenOption.CREATE_NEW);
                return;
            }
            var sender = new JavaMailSenderImpl();
            sender.setHost(env.getRequiredProperty("AEGISCARE_SMTP_HOST"));
            sender.setPort(env.getProperty("AEGISCARE_SMTP_PORT", Integer.class, 587));
            sender.setUsername(env.getRequiredProperty("AEGISCARE_SMTP_USER"));
            sender.setPassword(env.getRequiredProperty("AEGISCARE_SMTP_PASSWORD"));
            var settings = sender.getJavaMailProperties();
            settings.setProperty("mail.smtp.auth", "true");
            settings.setProperty("mail.smtp.starttls.enable", "true");
            settings.setProperty("mail.smtp.starttls.required", "true");
            settings.setProperty("mail.smtp.ssl.checkserveridentity", "true");
            for (String name : new String[]{"connectiontimeout", "timeout", "writetimeout"}) {
                settings.setProperty("mail.smtp." + name, "5000");
            }
            var message = new SimpleMailMessage();
            message.setFrom(env.getRequiredProperty("AEGISCARE_SMTP_FROM"));
            message.setTo(recipient);
            message.setSubject(title);
            message.setText(text);
            sender.send(message);
        } catch (Exception ex) {
            // SMTP exceptions can contain recipients, credentials and transport details.
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Staff mail delivery failed.");
        }
    }
}
