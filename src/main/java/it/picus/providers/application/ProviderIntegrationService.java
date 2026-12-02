package it.picus.providers.application;

import it.picus.matching.api.*;
import it.picus.providers.api.*;
import it.picus.territory.api.TerritorySchedulingLookup;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@Transactional(readOnly = true)
public class ProviderIntegrationService implements ProviderSelectionLookup, ProviderCalendarLookup {
    private final ProviderOfferSelectionLookup optOffers;
    private final ProfessionalOfferSelectionLookup professionalOffers;
    private final TerritorySchedulingLookup optCalendars;
    public ProviderIntegrationService(ProviderOfferSelectionLookup optOffers,
            ProfessionalOfferSelectionLookup professionalOffers, TerritorySchedulingLookup optCalendars) {
        this.optOffers = optOffers; this.professionalOffers = professionalOffers; this.optCalendars = optCalendars;
    }
    @Override @Transactional(propagation = Propagation.MANDATORY)
    public Optional<ProviderSelectionView> lockEligible(UUID offerId, ProviderKey expectedProvider) {
        Objects.requireNonNull(expectedProvider, "expectedProvider");
        if (expectedProvider.kind() == ProviderKind.OPT) {
            return optOffers.lockEligible(offerId).filter(o -> o.organizationId().equals(expectedProvider.id()))
                    .map(o -> new ProviderSelectionView(o.id(), o.version(), expectedProvider,
                            new ProposalRecipient(ProposalRecipient.Type.OPT_ORGANIZATION, o.organizationId()),
                            o.measureId(), o.municipalityCode(), o.modes(), o.venue(), o.availability(), o.unavailability()));
        }
        return professionalOffers.lockEligible(offerId)
                .filter(o -> o.kind() == expectedProvider.kind() && o.operatorId().equals(expectedProvider.id()))
                .map(o -> new ProviderSelectionView(o.id(), o.version(), expectedProvider,
                        new ProposalRecipient(ProposalRecipient.Type.PROGRAM_OPERATOR, o.operatorId()),
                        o.measureId(), o.municipalityCode(), o.modes(), o.venue(), o.availability(), o.unavailability()));
    }
    @Override @Transactional(propagation = Propagation.MANDATORY)
    public void lock(ProviderKey provider) {
        Objects.requireNonNull(provider, "provider");
        if (provider.kind() == ProviderKind.OPT) optCalendars.lockOptTerritory(provider.id());
        else professionalOffers.lockCalendar(provider.id());
    }
}
