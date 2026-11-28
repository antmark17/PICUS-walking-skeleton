package it.picus.matching.infrastructure;

import it.picus.matching.api.*;
import it.picus.matching.application.ProviderCandidateSource;
import it.picus.providers.api.*;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Adapter sulle offerte reali G2; destinatario sempre la OPT, anche per sue risorse esterne. */
@Component
public class OptOfferCandidateSource implements ProviderCandidateSource {
    private final ProviderOfferLookup offers;
    public OptOfferCandidateSource(ProviderOfferLookup offers) { this.offers = offers; }
    @Override public ProviderKind kind() { return ProviderKind.OPT; }
    @Override public List<ProviderSupply> findForMeasure(UUID measureId) {
        return offers.findEligibleForMeasure(measureId).stream().map(offer -> new ProviderSupply(offer.id(), offer.version(),
                new ProviderKey(ProviderKind.OPT, offer.organizationId()),
                new ProposalRecipient(ProposalRecipient.Type.OPT_ORGANIZATION, offer.organizationId()), offer.measureId(),
                offer.municipalityCode(), offer.eligible(), offer.status() == ProviderOfferStatus.APPROVED,
                offer.modes(), offer.venue(), offer.availability(), offer.unavailability())).toList();
    }
}
