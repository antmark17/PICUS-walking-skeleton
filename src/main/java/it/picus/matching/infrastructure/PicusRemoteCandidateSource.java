package it.picus.matching.infrastructure;

import it.picus.matching.api.*;
import it.picus.matching.application.ProviderCandidateSource;
import it.picus.providers.api.*;
import java.util.*;
import org.springframework.stereotype.Component;

@Component
public class PicusRemoteCandidateSource implements ProviderCandidateSource {
    private final ProfessionalOfferLookup offers;
    public PicusRemoteCandidateSource(ProfessionalOfferLookup offers) { this.offers = offers; }
    @Override public ProviderKind kind() { return ProviderKind.PICUS_REMOTE; }
    @Override public List<ProviderSupply> findForMeasure(UUID measureId) {
        return offers.findEligibleForMeasure(measureId, kind()).stream().map(offer -> new ProviderSupply(
                offer.id(), offer.version(), new ProviderKey(kind(), offer.operatorId()),
                new ProposalRecipient(ProposalRecipient.Type.PROGRAM_OPERATOR, offer.operatorId()), offer.measureId(),
                Optional.empty(), offer.eligible(), offer.status() == ProviderOfferStatus.APPROVED,
                offer.modes(), offer.venue(), offer.availability(), offer.unavailability())).toList();
    }
}
