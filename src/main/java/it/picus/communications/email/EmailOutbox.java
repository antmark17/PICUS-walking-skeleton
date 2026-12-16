package it.picus.communications.email;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Outbox transazionale (ADR-017): tentativi limitati con attesa crescente, recuperabile dopo un riavvio.
 * La consegna e "almeno una volta": non promette l'esattamente una volta.
 */
@Component
public class EmailOutbox {
    public static final int MAX_ATTEMPTS = 5;
    private static final Logger LOG = LoggerFactory.getLogger(EmailOutbox.class);

    private final EmailOutboxRepository messages;
    private final EmailTransport transport;
    private final boolean enabled;

    public EmailOutbox(EmailOutboxRepository messages, EmailTransport transport,
            @Value("${picus.mail.mode:disabled}") String mode) {
        this.messages = messages;
        this.transport = transport;
        this.enabled = !"disabled".equalsIgnoreCase(mode);
    }

    public boolean enabled() { return enabled; }

    /** Il database arrotonda ai microsecondi: ai millisecondi un messaggio appena accodato e subito dovuto. */
    private static Instant now() { return Instant.now().truncatedTo(ChronoUnit.MILLIS); }

    @Transactional
    public void enqueue(String recipient, String subject, String body) {
        // Senza trasporto configurato non si accumulano messaggi destinati a partire molto dopo.
        if (enabled) messages.save(new EmailOutboxEntity(recipient, subject, body, now()));
    }

    @Scheduled(initialDelayString = "${picus.mail.dispatch-delay:PT10S}", fixedDelayString = "${picus.mail.dispatch-delay:PT10S}")
    @Transactional
    public void dispatch() {
        dispatch(now());
    }

    @Transactional
    public void dispatch(Instant instant) {
        if (!enabled) return;
        var now = instant.truncatedTo(ChronoUnit.MILLIS);
        for (var message : messages.findTop50BySentAtIsNullAndAttemptsLessThanAndNextAttemptAtLessThanEqualOrderByCreatedAt(
                MAX_ATTEMPTS, now)) {
            message.attempts++;
            try {
                transport.send(message.recipient, message.subject, message.body);
                message.sentAt = now;
                message.lastError = null;
            } catch (Exception failure) {
                // Solo il tipo di errore: indirizzi e testo non finiscono nei log.
                message.lastError = failure.getClass().getSimpleName();
                message.nextAttemptAt = now.plus(Duration.ofMinutes(1L << (2 * (message.attempts - 1))));
                LOG.warn("Invio email non riuscito ({}), tentativo {} di {}", message.lastError, message.attempts, MAX_ATTEMPTS);
            }
        }
    }
}
