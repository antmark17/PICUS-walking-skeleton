package it.picus.communications.domain;

import it.picus.identity.api.ActorRole;
import it.picus.identity.api.CommunicationRecipientDirectory.Recipient;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import static it.picus.communications.api.CommunicationModels.*;

/** Internal persistence port. No JPA entity crosses the module boundary. */
public interface CommunicationRepository {
    record Message(Summary summary, String body, String targetLabel, List<Recipient> recipients) {
        public Message { recipients = List.copyOf(recipients); }
    }
    List<Group> groups();
    Optional<Group> group(UUID id, boolean lock);
    Group createGroup(String name, ActorRole role, Set<UUID> members);
    Group updateGroup(UUID id, long version, String name, Set<UUID> members);
    void publish(Message message, List<AttachmentUpload> files);
    List<Summary> sent();
    List<Summary> inbox(Recipient recipient);
    Optional<Message> message(UUID id);
    boolean isRecipient(UUID messageId, Recipient recipient);
    List<AttachmentInfo> attachments(UUID messageId);
    Optional<Download> download(UUID messageId, UUID attachmentId);
}
