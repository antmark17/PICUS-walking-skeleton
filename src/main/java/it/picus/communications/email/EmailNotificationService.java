package it.picus.communications.email;

import it.picus.communications.api.CommunicationPublished;
import it.picus.communications.api.EmailPreferencesUseCases;
import it.picus.identity.api.ActorRole;
import it.picus.identity.api.CurrentActorProvider;
import it.picus.identity.api.ProviderAccountLookup;
import it.picus.matching.api.ProposalRecipient;
import it.picus.requests.api.ProposalSubmitted;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Preferenze degli account e composizione dei messaggi: nessun dato degli assistiti, solo riferimenti e link. */
@Service
@Transactional(readOnly = true)
public class EmailNotificationService implements EmailPreferencesUseCases {
    private static final Pattern ADDRESS = Pattern.compile("[^@\\s<>,;\"]+@[^@\\s<>,;\"]+\\.[^@\\s<>,;\"]+");
    private static final Duration TOKEN_LIFETIME = Duration.ofHours(24);
    private static final Duration RESEND_PAUSE = Duration.ofMinutes(1);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final AccountEmailRepository addresses;
    private final EmailOutbox outbox;
    private final CurrentActorProvider actors;
    private final ProviderAccountLookup accounts;
    private final String baseUrl;

    public EmailNotificationService(AccountEmailRepository addresses, EmailOutbox outbox, CurrentActorProvider actors,
            ProviderAccountLookup accounts,
            @Value("${picus.mail.base-url:http://localhost:${server.port:8080}}") String baseUrl) {
        this.addresses = addresses;
        this.outbox = outbox;
        this.actors = actors;
        this.accounts = accounts;
        this.baseUrl = baseUrl.replaceAll("/+$", "");
    }

    private record Owner(UUID id, ActorRole role) {}

    private Owner owner() {
        var actor = actors.currentActor();
        return switch (actor.role()) {
            case OPT -> new Owner(actor.organizationId().orElseThrow(), ActorRole.OPT);
            case OPERATORE -> new Owner(actor.operatorId().orElseThrow(), ActorRole.OPERATORE);
            default -> throw new AccessDeniedException("Le notifiche email riguardano gli account OPT e operatore");
        };
    }

    @Override public Settings mine() {
        return addresses.findById(owner().id())
                .map(e -> new Settings(e.address, e.verifiedAt != null, e.notifyCommunications, e.notifyProposals, outbox.enabled()))
                .orElseGet(() -> new Settings(null, false, true, true, outbox.enabled()));
    }

    @Override @Transactional public void changeAddress(String address) {
        var owner = owner();
        String value = address == null ? "" : address.strip();
        if (value.length() > 254 || !ADDRESS.matcher(value).matches()) {
            throw new IllegalArgumentException("Indirizzo email non valido");
        }
        var entity = addresses.findById(owner.id()).orElseGet(() -> new AccountEmailEntity(owner.id(), owner.role()));
        if (value.equalsIgnoreCase(entity.address) && entity.verifiedAt != null) return;
        entity.address = value;
        entity.verifiedAt = null;
        entity.tokenIssuedAt = null;
        sendVerification(entity);
    }

    @Override @Transactional public void resendVerification() {
        var entity = addresses.findById(owner().id()).orElseThrow(() -> new IllegalArgumentException("Nessun indirizzo registrato"));
        if (entity.verifiedAt == null) sendVerification(entity);
    }

    private void sendVerification(AccountEmailEntity entity) {
        var now = Instant.now();
        if (entity.tokenIssuedAt != null && entity.tokenIssuedAt.plus(RESEND_PAUSE).isAfter(now)) return;
        var bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        var token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        entity.tokenHash = hash(token);
        entity.tokenIssuedAt = now;
        entity.tokenExpiresAt = now.plus(TOKEN_LIFETIME);
        addresses.save(entity);
        outbox.enqueue(entity.address, "PICUS: conferma il tuo indirizzo email",
                "Per ricevere le notifiche di PICUS conferma questo indirizzo entro 24 ore:\n\n"
                        + baseUrl + "/notifications/verify?token=" + token
                        + "\n\nSe non hai richiesto tu la notifica, ignora il messaggio.\n");
    }

    @Override @Transactional public void changePreferences(boolean communications, boolean proposals) {
        var entity = addresses.findById(owner().id()).orElseThrow(() -> new IllegalArgumentException("Registra prima un indirizzo"));
        entity.notifyCommunications = communications;
        entity.notifyProposals = proposals;
    }

    @Override @Transactional public void removeAddress() {
        addresses.findById(owner().id()).ifPresent(addresses::delete);
    }

    @Override @Transactional public boolean confirm(String token) {
        if (token == null || token.isBlank() || token.length() > 100) return false;
        var entity = addresses.findByTokenHash(hash(token)).orElse(null);
        if (entity == null || entity.tokenExpiresAt == null || entity.tokenExpiresAt.isBefore(Instant.now())) return false;
        entity.verifiedAt = Instant.now();
        entity.tokenHash = null;
        entity.tokenExpiresAt = null;
        return true;
    }

    /** Solo per i dati dimostrativi: recapiti .test, gia verificati, che non sovrascrivono quelli esistenti. */
    @Transactional
    public void registerSimulated(UUID ownerId, ActorRole role, String address) {
        if (!address.endsWith(".test")) throw new IllegalArgumentException("Solo indirizzi dimostrativi .test");
        if (addresses.existsById(ownerId)) return;
        var entity = new AccountEmailEntity(ownerId, role);
        entity.address = address;
        entity.verifiedAt = Instant.now();
        addresses.save(entity);
    }

    @EventListener
    public void on(CommunicationPublished event) {
        String area = event.role() == ActorRole.OPT ? "opt" : "operator";
        for (UUID recipient : event.recipientIds()) {
            addresses.findById(recipient)
                    .filter(e -> e.verifiedAt != null && e.notifyCommunications && e.role == event.role() && active(e))
                    .ifPresent(e -> outbox.enqueue(e.address, "PICUS: nuova comunicazione del Banco Alimentare",
                            "Hai una nuova comunicazione (riferimento " + reference(event.communicationId()) + ").\n\n"
                                    + "Leggila in PICUS: " + baseUrl + "/" + area + "/communications/" + event.communicationId() + "\n"));
        }
    }

    @EventListener
    public void on(ProposalSubmitted event) {
        boolean opt = event.recipient().type() == ProposalRecipient.Type.OPT_ORGANIZATION;
        addresses.findById(event.recipient().id())
                .filter(e -> e.verifiedAt != null && e.notifyProposals && active(e))
                .ifPresent(e -> outbox.enqueue(e.address, "PICUS: nuova proposta di erogazione",
                        "Hai ricevuto una proposta per la misura \"" + event.measureName() + "\" (riferimento "
                                + reference(event.proposalId()) + ").\n\n"
                                + "Rispondi in PICUS: " + baseUrl + (opt ? "/opt" : "/operator") + "/proposals\n"));
    }

    private boolean active(AccountEmailEntity entity) {
        return entity.role == ActorRole.OPT ? accounts.organizationHasActiveAccount(entity.ownerId)
                : accounts.operatorHasActiveAccount(entity.ownerId);
    }

    private static String reference(UUID id) {
        return id.toString().substring(0, 8);
    }

    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
