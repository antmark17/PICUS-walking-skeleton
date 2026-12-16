package it.picus.communications.web;

import jakarta.mail.internet.MimeMessage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Properties;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.server.ResponseStatusException;

/**
 * Posta di prova: con picus.mail.mode=file i messaggi restano sul computer e il Banco li consulta qui durante
 * le dimostrazioni. Con SMTP o con l'invio disattivato la pagina non esiste.
 */
@Controller
public class TestMailboxController {
    private static final int LIMIT = 50;
    private static final Pattern LINK = Pattern.compile("https?://\\S+");

    public record Line(String text, String href) {}
    public record Message(String recipient, String subject, Instant sentAt, List<Line> lines) {}

    private final boolean active;
    private final Path directory;
    private final String baseUrl;

    public TestMailboxController(@Value("${picus.mail.mode:disabled}") String mode,
            @Value("${picus.mail.directory:./.local-data/mail}") String directory,
            @Value("${picus.mail.base-url:http://localhost:${server.port:8080}}") String baseUrl) {
        this.active = "file".equalsIgnoreCase(mode);
        this.directory = Path.of(directory);
        this.baseUrl = baseUrl.replaceAll("/+$", "");
    }

    @GetMapping("/banco/mail")
    public String mailbox(Model model) throws IOException {
        if (!active) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        model.addAttribute("messages", messages());
        return "notifications/mailbox";
    }

    private List<Message> messages() throws IOException {
        if (!Files.isDirectory(directory)) return List.of();
        List<Path> files;
        try (var stream = Files.list(directory)) {
            // Il nome inizia con l'istante di invio: l'ordine alfabetico e quello cronologico.
            files = stream.filter(f -> f.getFileName().toString().endsWith(".eml"))
                    .sorted(Comparator.comparing((Path f) -> f.getFileName().toString()).reversed()).limit(LIMIT).toList();
        }
        var messages = new ArrayList<Message>();
        for (Path file : files) {
            try (var in = Files.newInputStream(file)) {
                var mime = new MimeMessage(jakarta.mail.Session.getInstance(new Properties()), in);
                var lines = String.valueOf(mime.getContent()).strip().lines().map(this::line).toList();
                messages.add(new Message(mime.getAllRecipients()[0].toString(), mime.getSubject(),
                        mime.getSentDate() == null ? null : mime.getSentDate().toInstant(), lines));
            } catch (Exception unreadable) {
                // Un file incompleto (scrittura in corso) compare alla visita successiva.
            }
        }
        return messages;
    }

    /** Solo i collegamenti a questa installazione diventano cliccabili. */
    private Line line(String text) {
        var link = LINK.matcher(text);
        if (link.find() && link.group().startsWith(baseUrl + "/")) {
            return new Line(text.substring(0, link.start()).strip(), link.group().substring(baseUrl.length()));
        }
        return new Line(text, null);
    }
}
