package it.picus.communications.infrastructure.persistence;

import it.picus.identity.api.ActorRole;
import jakarta.persistence.*;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "communication_groups")
public class CommunicationGroupEntity {
    @Id UUID id;
    @Column(nullable = false, length = 120) String name;
    @Enumerated(EnumType.STRING) @Column(name = "recipient_role", nullable = false, length = 20) ActorRole role;
    @ElementCollection
    @CollectionTable(name = "communication_group_members", joinColumns = @JoinColumn(name = "group_id"),
            uniqueConstraints = @UniqueConstraint(columnNames = {"group_id", "member_id"}))
    @Column(name = "member_id", nullable = false)
    Set<UUID> members = new HashSet<>();
    @Version Long version;
    protected CommunicationGroupEntity() {}
}
