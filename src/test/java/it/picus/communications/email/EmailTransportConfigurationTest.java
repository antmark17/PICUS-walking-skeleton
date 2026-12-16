package it.picus.communications.email;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.env.MockEnvironment;

class EmailTransportConfigurationTest {
    @SuppressWarnings("unchecked")
    private final ObjectProvider<JavaMailSender> noSender = mock(ObjectProvider.class);

    @Test void theAcademicProfileNeverSendsRealMail() {
        var academic = new MockEnvironment();
        academic.setActiveProfiles("academic");
        assertThrows(IllegalStateException.class, () -> new EmailConfiguration()
                .emailTransport(academic, noSender, "smtp", "unused", "a@example.test"));
    }

    @Test void theLocalTransportWritesAReadableMessageAndSmtpWithoutAHostFailsFast(@TempDir Path dir) throws Exception {
        var configuration = new EmailConfiguration();
        configuration.emailTransport(new MockEnvironment(), noSender, "file", dir.toString(), "no-reply@example.test")
                .send("destinatario@example.test", "Oggetto di prova", "Corpo di prova");
        try (var files = Files.list(dir)) {
            var eml = Files.readString(files.findFirst().orElseThrow());
            assertTrue(eml.contains("To: destinatario@example.test"));
            assertTrue(eml.contains("Subject: Oggetto di prova"));
        }
        assertThrows(IllegalStateException.class, () -> configuration
                .emailTransport(new MockEnvironment(), noSender, "smtp", "unused", "a@example.test"));
    }
}
