package it.picus.matching.api;

import java.util.Objects;
import java.util.UUID;

/** Destinatario risolto dal backend, mai dal form del Banco. */
public record ProposalRecipient(Type type, UUID id) {
    public enum Type { OPT_ORGANIZATION, PROGRAM_OPERATOR }
    public ProposalRecipient { Objects.requireNonNull(type, "type"); Objects.requireNonNull(id, "id"); }
}
