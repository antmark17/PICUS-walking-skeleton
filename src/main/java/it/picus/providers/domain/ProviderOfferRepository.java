package it.picus.providers.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProviderOfferRepository {
    ProviderOffer save(ProviderOffer offer);
    Optional<ProviderOffer> findById(UUID id);
    Optional<ProviderOffer> findByIdForUpdate(UUID id);
    Optional<ProviderOffer> findByOrganizationIdAndMeasureId(UUID organizationId, UUID measureId);
    List<ProviderOffer> findByOrganizationId(UUID organizationId);
    List<ProviderOffer> findAll();
    List<ProviderOffer> findApprovedByMeasure(UUID measureId);
    void appendEvent(ProviderOfferEvent event);
    List<ProviderOfferEvent> history(UUID offerId);
}
