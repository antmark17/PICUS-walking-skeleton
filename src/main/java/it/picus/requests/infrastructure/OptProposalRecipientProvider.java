package it.picus.requests.infrastructure;

import it.picus.identity.api.*;
import it.picus.organizations.api.OrganizationLookup;
import it.picus.operators.api.OperatorDirectory;
import it.picus.matching.api.ProposalRecipient;
import it.picus.requests.application.CurrentProposalRecipientProvider;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

@Component
public class OptProposalRecipientProvider implements CurrentProposalRecipientProvider {
    private final CurrentActorProvider actors;
    private final OrganizationLookup organizations;
    private final OperatorDirectory operators;
    public OptProposalRecipientProvider(CurrentActorProvider actors, OrganizationLookup organizations, OperatorDirectory operators) {
        this.actors = actors; this.organizations = organizations; this.operators = operators;
    }
    @Override public ProposalRecipient currentRecipient() {
        var actor = actors.currentActor();
        if (actor.role() == ActorRole.OPERATORE) {
            var operatorId = actor.operatorId().orElseThrow(() -> new AccessDeniedException("Operatore non identificato"));
            operators.findById(operatorId)
                    .filter(o -> o.active() && o.personalAccountEligible() && o.type().isPersonalAccountEligible())
                    .orElseThrow(() -> new AccessDeniedException("Operatore non abilitato"));
            return new ProposalRecipient(ProposalRecipient.Type.PROGRAM_OPERATOR, operatorId);
        }
        if (actor.role() != ActorRole.OPT) throw new AccessDeniedException("Risposta riservata all'erogatore destinatario");
        var id = actor.organizationId().orElseThrow(() -> new AccessDeniedException("OPT non identificata"));
        if (!organizations.existsById(id)) throw new AccessDeniedException("OPT non riconosciuta");
        return new ProposalRecipient(ProposalRecipient.Type.OPT_ORGANIZATION, id);
    }
}
