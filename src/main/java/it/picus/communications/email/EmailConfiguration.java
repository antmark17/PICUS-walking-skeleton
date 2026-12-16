package it.picus.communications.email;

import jakarta.mail.internet.MimeMessage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Properties;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * picus.mail.mode: disabled (predefinito) | file (scrive .eml in locale) | smtp (spring.mail.* esterni).
 * Host, utente e password SMTP arrivano solo dall'ambiente, mai dal repository.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
public class EmailConfiguration {

    @Bean
    EmailTransport emailTransport(Environment environment, ObjectProvider<JavaMailSender> sender,
            @Value("${picus.mail.mode:disabled}") String mode,
            @Value("${picus.mail.directory:./.local-data/mail}") String directory,
            @Value("${picus.mail.from:no-reply@picus.example.test}") String from) {
        return switch (mode.toLowerCase(java.util.Locale.ROOT)) {
            case "disabled" -> (to, subject, body) -> { };
            case "file" -> (to, subject, body) -> writeEml(Path.of(directory), from, to, subject, body);
            case "smtp" -> {
                if (environment.acceptsProfiles(Profiles.of("academic"))) {
                    throw new IllegalStateException("Il profilo academic non puo spedire email reali: usare picus.mail.mode=file");
                }
                var smtp = sender.getIfAvailable();
                if (smtp == null) throw new IllegalStateException("picus.mail.mode=smtp richiede spring.mail.host");
                yield (to, subject, body) -> smtp.send(message(smtp.createMimeMessage(), from, to, subject, body));
            }
            default -> throw new IllegalStateException("picus.mail.mode non valido: " + mode);
        };
    }

    private static MimeMessage message(MimeMessage message, String from, String to, String subject, String body)
            throws Exception {
        var helper = new MimeMessageHelper(message, false, StandardCharsets.UTF_8.name());
        helper.setFrom(from);
        helper.setTo(to);
        helper.setSubject(subject);
        helper.setText(body, false);
        return message;
    }

    private static void writeEml(Path directory, String from, String to, String subject, String body) throws Exception {
        Files.createDirectories(directory);
        // Without mail.from, JavaMail resolves the local host name to build the Message-ID:
        // on Windows that takes several seconds per message.
        var properties = new Properties();
        properties.setProperty("mail.from", from);
        var mime = message(new MimeMessage(jakarta.mail.Session.getInstance(properties)), from, to, subject, body);
        var file = directory.resolve(Instant.now().toEpochMilli() + "-" + UUID.randomUUID().toString().substring(0, 8) + ".eml");
        try (var out = Files.newOutputStream(file)) {
            mime.writeTo(out);
        }
    }
}
