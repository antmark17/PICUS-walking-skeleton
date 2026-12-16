package it.picus.communications.application;

import it.picus.communications.api.CommunicationPublished;
import it.picus.communications.api.CommunicationUseCases;
import it.picus.communications.domain.AttachmentPolicy;
import it.picus.communications.domain.CommunicationRepository;
import it.picus.identity.api.ActorRole;
import it.picus.identity.api.CurrentActorProvider;
import it.picus.identity.api.CommunicationRecipientDirectory;
import it.picus.identity.api.CommunicationRecipientDirectory.Recipient;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import static it.picus.communications.api.CommunicationModels.*;

@Service
@Transactional(readOnly = true)
public class CommunicationService implements CommunicationUseCases {
    private final CommunicationRepository repository;
    private final CommunicationRecipientDirectory directory;
    private final CurrentActorProvider actors;
    public CommunicationService(CommunicationRepository repository, CommunicationRecipientDirectory directory,
                                CurrentActorProvider actors) {
        this.repository = repository; this.directory = directory; this.actors = actors;
    }
    @Override public List<Group> groups() { requireBanco(); return repository.groups(); }
    @Override public Group group(UUID id) { requireBanco(); return findGroup(id, false); }
    @Override public List<Recipient> candidates(ActorRole role) { requireBanco(); return directory.listEligible(validRole(role)); }
    @Override @Transactional public Group createGroup(String name, ActorRole role, Set<UUID> members) {
        requireBanco(); validRole(role);
        validateMembers(role, members, Set.of());
        return repository.createGroup(text(name, 120), role, members);
    }
    @Override @Transactional public Group updateGroup(UUID id, long version, String name, Set<UUID> members) {
        requireBanco();
        var current = findGroup(id, false);
        if (current.version() != version) throw stale();
        validateMembers(current.role(), members, current.members());
        return repository.updateGroup(id, version, text(name, 120), members);
    }
    @org.springframework.beans.factory.annotation.Autowired private org.springframework.context.ApplicationEventPublisher events;
    @Override public Preview preview(Selection selection) {
        requireBanco(); return resolve(selection, false, UUID.randomUUID(), Instant.now());
    }
    @Override @Transactional public UUID send(Preview preview, String subject, String body, List<AttachmentUpload> attachments) {
        String sender = requireBanco();
        if (preview == null || preview.token() == null || preview.createdAt() == null
                || preview.createdAt().plus(Duration.ofMinutes(30)).isBefore(Instant.now())) throw stale();
        var current = resolve(preview.selection(), true, preview.token(), preview.createdAt());
        if (!new HashSet<>(preview.recipients()).equals(new HashSet<>(current.recipients()))
                || !preview.targetLabel().equals(current.targetLabel())) throw stale();
        if (current.recipients().isEmpty()) throw new IllegalArgumentException("Nessun destinatario autorizzato");
        var validatedFiles = AttachmentPolicy.validate(attachments);
        var summary = new Summary(preview.token(), text(subject, 200), sender, Instant.now(), current.targetLabel());
        repository.publish(new CommunicationRepository.Message(summary, text(body, 10000),
                current.targetLabel(), current.recipients()), validatedFiles);
        // Il canale email si aggancia qui: scrive solo nell'outbox, quindi un errore SMTP non tocca la pubblicazione.
        current.recipients().stream().collect(java.util.stream.Collectors.groupingBy(r -> r.role())).forEach((role, group) ->
                events.publishEvent(new CommunicationPublished(summary.id(), role, group.stream().map(r -> r.id()).toList())));
        return summary.id();
    }
    @Override public List<Summary> listSent() { requireBanco(); return repository.sent(); }
    @Override public List<Summary> listMine() { return repository.inbox(requireRecipient()); }
    @Override public Detail detail(UUID id) {
        boolean banco = authorizeMessage(id);
        var message = repository.message(id).orElseThrow(CommunicationService::missing);
        return new Detail(message.summary(), message.body(), banco ? message.targetLabel() : "",
                banco ? message.recipients() : List.of(), repository.attachments(id));
    }
    @Override public Download download(UUID messageId, UUID attachmentId) {
        authorizeMessage(messageId);
        return repository.download(messageId, attachmentId).orElseThrow(CommunicationService::missing);
    }
    private Preview resolve(Selection selection, boolean lock, UUID token, Instant createdAt) {
        if (selection == null) throw new IllegalArgumentException("Selezione obbligatoria");
        var role = validRole(selection.role());
        var candidates = directory.listEligible(role);
        if (selection.groupId() == null) return new Preview(token, selection,
                role == ActorRole.OPT ? "Tutte le OPT" : "Tutti gli operatori", candidates, 0, createdAt);
        var group = findGroup(selection.groupId(), lock);
        if (group.role() != role) throw new IllegalArgumentException("Categoria del gruppo non coerente");
        var members = candidates.stream().filter(r -> group.members().contains(r.id())).toList();
        return new Preview(token, selection, group.name(), members, group.members().size() - members.size(), createdAt);
    }
    private void validateMembers(ActorRole role, Set<UUID> members, Set<UUID> retained) {
        if (members == null || members.isEmpty() || members.stream().anyMatch(java.util.Objects::isNull)) throw new IllegalArgumentException("Indicare almeno un membro");
        var allowed = directory.listEligible(role).stream().map(Recipient::id).collect(Collectors.toSet());
        allowed.addAll(retained); // Previously selected members may remain in a group after revocation.
        if (!allowed.containsAll(members)) throw new IllegalArgumentException("Membro non autorizzato o categoria errata");
    }
    private boolean authorizeMessage(UUID id) {
        var actor = actors.currentActor();
        if (actor == null) throw new AccessDeniedException("Accesso non consentito");
        if (actor.role() == ActorRole.BANCO) return true;
        if (!repository.isRecipient(id, requireRecipient())) throw missing();
        return false;
    }
    private Recipient requireRecipient() {
        var actor = actors.currentActor();
        if (actor == null || (actor.role() != ActorRole.OPT && actor.role() != ActorRole.OPERATORE))
            throw new AccessDeniedException("Casella riservata ai destinatari");
        UUID id = (actor.role() == ActorRole.OPT ? actor.organizationId() : actor.operatorId())
                .orElseThrow(() -> new AccessDeniedException("Destinatario non valido"));
        return directory.findEligible(actor.role(), id).filter(r -> r.username().equals(actor.username()))
                .orElseThrow(() -> new AccessDeniedException("Account non autorizzato"));
    }
    private String requireBanco() {
        var actor = actors.currentActor();
        if (actor == null || actor.role() != ActorRole.BANCO) throw new AccessDeniedException("Funzione riservata al Banco");
        return actor.username();
    }
    private Group findGroup(UUID id, boolean lock) { return repository.group(id, lock).orElseThrow(CommunicationService::missing); }
    private static ActorRole validRole(ActorRole role) {
        if (role != ActorRole.OPT && role != ActorRole.OPERATORE) throw new IllegalArgumentException("Categoria non valida");
        return role;
    }
    private static String text(String value, int max) {
        if (value == null || value.isBlank() || value.length() > max) throw new IllegalArgumentException("Campo mancante o troppo lungo");
        return value.strip();
    }
    private static OptimisticLockingFailureException stale() { return new OptimisticLockingFailureException("Anteprima o versione non aggiornata"); }
    private static NoSuchElementException missing() { return new NoSuchElementException("Risorsa non disponibile"); }
}
