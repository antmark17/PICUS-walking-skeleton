package it.picus.matching.infrastructure;

import it.picus.matching.api.*;
import it.picus.matching.application.ProviderCandidateSource;
import it.picus.providers.api.*;
import java.util.*;
import org.springframework.stereotype.Component;

@Component
public class ProgramOperatorCandidateSource implements ProviderCandidateSource {
    private final ProfessionalOfferLookup offers;
    public ProgramOperatorCandidateSource(ProfessionalOfferLookup offers) { this.offers = offers; }
    @Override public ProviderKind kind() { return ProviderKind.PROGRAM_OPERATOR; }
    @Override public List<ProviderSupply> findForMeasure(UUID measureId) {
        return offers.findEligibleForMeasure(measureId, kind()).stream().map(this::supply).toList();
    }
    private ProviderSupply supply(ProfessionalOfferView offer) {
        return new ProviderSupply(offer.id(), offer.version(), new ProviderKey(kind(), offer.operatorId()),
                new ProposalRecipient(ProposalRecipient.Type.PROGRAM_OPERATOR, offer.operatorId()), offer.measureId(),
                offer.municipalityCode(), offer.eligible(), offer.status() == ProviderOfferStatus.APPROVED,
                offer.modes(), offer.venue(), offer.availability(), offer.unavailability());
    }
}
