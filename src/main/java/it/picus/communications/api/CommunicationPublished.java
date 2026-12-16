package it.picus.communications.api;

import it.picus.identity.api.ActorRole;
import java.util.List;
import java.util.UUID;

/** Evento interno, emesso nella stessa transazione della pubblicazione. */
public record CommunicationPublished(UUID communicationId, ActorRole role, List<UUID> recipientIds) {}
