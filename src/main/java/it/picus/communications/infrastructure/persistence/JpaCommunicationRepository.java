package it.picus.communications.infrastructure.persistence;

import it.picus.communications.domain.CommunicationRepository;
import it.picus.identity.api.ActorRole;
import it.picus.identity.api.CommunicationRecipientDirectory.Recipient;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Repository;
import java.util.Comparator;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import static it.picus.communications.api.CommunicationModels.*;

@Repository
public class JpaCommunicationRepository implements CommunicationRepository {
    private final EntityManager em;
    public JpaCommunicationRepository(EntityManager em) { this.em = em; }

    @Override public List<Group> groups() {
        return em.createQuery("select g from CommunicationGroupEntity g order by g.name, g.id", CommunicationGroupEntity.class)
                .getResultList().stream().map(this::toGroup).toList();
    }
    @Override public Optional<Group> group(UUID id, boolean lock) {
        var entity = lock ? em.find(CommunicationGroupEntity.class, id, LockModeType.PESSIMISTIC_READ)
                : em.find(CommunicationGroupEntity.class, id);
        return Optional.ofNullable(entity).map(this::toGroup);
    }
    @Override public Group createGroup(String name, ActorRole role, Set<UUID> members) {
        var e = new CommunicationGroupEntity();
        e.id = UUID.randomUUID(); e.name = name; e.role = role; e.members.addAll(members);
        em.persist(e); em.flush(); return toGroup(e);
    }
    @Override public Group updateGroup(UUID id, long version, String name, Set<UUID> members) {
        var e = em.find(CommunicationGroupEntity.class, id, LockModeType.PESSIMISTIC_WRITE);
        if (e == null) throw new NoSuchElementException("Gruppo non trovato");
        if (e.version == null || e.version != version) throw new OptimisticLockingFailureException("Gruppo modificato");
        e.name = name;
        if (!e.members.equals(members)) { e.members.clear(); e.members.addAll(members); }
        em.flush(); return toGroup(e);
    }
    @Override public void publish(Message message, List<AttachmentUpload> files) {
        var e = new CommunicationMessageEntity();
        e.id = message.summary().id(); e.subject = message.summary().subject(); e.sender = message.summary().sender();
        e.sentAt = message.summary().sentAt(); e.body = message.body(); e.targetLabel = message.targetLabel();
        message.recipients().forEach(r -> e.recipients.add(new CommunicationRecipientSnapshot(r)));
        em.persist(e);
        for (var file : files) {
            var a = new CommunicationAttachmentEntity();
            a.id = UUID.randomUUID(); a.message = e; a.filename = file.filename();
            a.content = file.bytes(); a.size = a.content.length; em.persist(a);
        }
        em.flush();
    }
    @Override public List<Summary> sent() {
        return em.createQuery("select m from CommunicationMessageEntity m order by m.sentAt desc, m.id desc", CommunicationMessageEntity.class)
                .getResultList().stream().map(this::summary).toList();
    }
    @Override public List<Summary> inbox(Recipient r) {
        return em.createQuery("select m from CommunicationMessageEntity m join m.recipients r "
                        + "where r.role = :role and r.recipientId = :id and r.username = :username order by m.sentAt desc, m.id desc",
                        CommunicationMessageEntity.class)
                .setParameter("role", r.role()).setParameter("id", r.id()).setParameter("username", r.username())
                .getResultList().stream().map(this::summary).toList();
    }
    @Override public Optional<Message> message(UUID id) {
        return Optional.ofNullable(em.find(CommunicationMessageEntity.class, id)).map(e -> new Message(summary(e), e.body,
                e.targetLabel, e.recipients.stream().map(CommunicationRecipientSnapshot::toRecipient)
                        .sorted(Comparator.comparing(Recipient::displayName).thenComparing(Recipient::id)).toList()));
    }
    @Override public boolean isRecipient(UUID messageId, Recipient r) {
        return em.createQuery("select count(m) from CommunicationMessageEntity m join m.recipients r "
                        + "where m.id = :message and r.role = :role and r.recipientId = :id and r.username = :username", Long.class)
                .setParameter("message", messageId).setParameter("role", r.role()).setParameter("id", r.id())
                .setParameter("username", r.username()).getSingleResult() > 0;
    }
    @Override public List<AttachmentInfo> attachments(UUID messageId) {
        return em.createQuery("select a.id, a.filename, a.size from CommunicationAttachmentEntity a "
                        + "where a.message.id = :id order by a.filename, a.id", Object[].class)
                .setParameter("id", messageId).getResultList().stream()
                .map(r -> new AttachmentInfo((UUID) r[0], (String) r[1], ((Number) r[2]).longValue())).toList();
    }
    @Override public Optional<Download> download(UUID messageId, UUID attachmentId) {
        return em.createQuery("select a from CommunicationAttachmentEntity a where a.id = :attachment and a.message.id = :message",
                        CommunicationAttachmentEntity.class).setParameter("attachment", attachmentId).setParameter("message", messageId)
                .getResultList().stream().findFirst().map(a -> new Download(a.filename, a.content));
    }
    private Group toGroup(CommunicationGroupEntity e) { return new Group(e.id, e.name, e.role, e.members, e.version); }
    private Summary summary(CommunicationMessageEntity e) { return new Summary(e.id, e.subject, e.sender, e.sentAt, e.targetLabel); }
}
