package it.picus.communications.api;

import it.picus.identity.api.ActorRole;
import it.picus.identity.api.CommunicationRecipientDirectory.Recipient;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class CommunicationModels {
    private CommunicationModels() {}

    public record Group(UUID id, String name, ActorRole role, Set<UUID> members, long version) {
        public Group { members = Set.copyOf(members); }
    }
    public record Selection(ActorRole role, UUID groupId) {}
    public record Preview(UUID token, Selection selection, String targetLabel, List<Recipient> recipients,
                          int excludedMembers, Instant createdAt) {
        public Preview { recipients = List.copyOf(recipients); }
    }
    public record AttachmentUpload(String filename, byte[] bytes) {
        public AttachmentUpload { bytes = bytes.clone(); }
        @Override public byte[] bytes() { return bytes.clone(); }
    }
    public record AttachmentInfo(UUID id, String filename, long size) {}
    public record Download(String filename, byte[] bytes) {
        public Download { bytes = bytes.clone(); }
        @Override public byte[] bytes() { return bytes.clone(); }
    }
    public record Summary(UUID id, String subject, String sender, Instant sentAt, String targetLabel) {}
    public record Detail(Summary summary, String body, String targetLabel, List<Recipient> recipients,
                         List<AttachmentInfo> attachments) {
        public Detail { recipients = List.copyOf(recipients); attachments = List.copyOf(attachments); }
    }
}
