package it.picus.requests.infrastructure;

import it.picus.identity.api.*;
import it.picus.organizations.api.OrganizationLookup;
import it.picus.matching.api.ProposalRecipient;
import it.picus.requests.application.CurrentProposalRecipientProvider;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

@Component
public class OptProposalRecipientProvider implements CurrentProposalRecipientProvider {
    private final CurrentActorProvider actors;
    private final OrganizationLookup organizations;
    public OptProposalRecipientProvider(CurrentActorProvider actors, OrganizationLookup organizations) {
        this.actors = actors; this.organizations = organizations;
    }
    @Override public ProposalRecipient currentRecipient() {
        var actor = actors.currentActor();
        if (actor.role() != ActorRole.OPT) throw new AccessDeniedException("Risposta riservata all'erogatore destinatario");
        var id = actor.organizationId().orElseThrow(() -> new AccessDeniedException("OPT non identificata"));
        if (!organizations.existsById(id)) throw new AccessDeniedException("OPT non riconosciuta");
        return new ProposalRecipient(ProposalRecipient.Type.OPT_ORGANIZATION, id);
    }
}
