package it.picus.communications.api;

import it.picus.identity.api.ActorRole;
import it.picus.identity.api.CommunicationRecipientDirectory.Recipient;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import static it.picus.communications.api.CommunicationModels.*;

/** Authorization and ownership are enforced in the application service. */
public interface CommunicationUseCases {
    List<Group> groups();
    Group group(UUID id);
    List<Recipient> candidates(ActorRole role);
    Group createGroup(String name, ActorRole role, Set<UUID> members);
    Group updateGroup(UUID id, long version, String name, Set<UUID> members);
    Preview preview(Selection selection);
    UUID send(Preview preview, String subject, String body, List<AttachmentUpload> attachments);
    List<Summary> listSent();
    List<Summary> listMine();
    Detail detail(UUID id);
    Download download(UUID messageId, UUID attachmentId);
}
