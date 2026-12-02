package it.picus.providers.domain;

import it.picus.matching.api.ProviderKind;
import java.util.*;

public interface ProfessionalOfferRepository {
    ProfessionalOffer save(ProfessionalOffer offer);
    Optional<ProfessionalOffer> findById(UUID id);
    Optional<ProfessionalOffer> findByIdForUpdate(UUID id);
    Optional<ProfessionalOffer> findByKindAndOperatorIdAndMeasureId(ProviderKind kind, UUID operatorId, UUID measureId);
    List<ProfessionalOffer> findByOperatorId(UUID operatorId);
    List<ProfessionalOffer> findAll();
    List<ProfessionalOffer> findApprovedByMeasureAndKind(UUID measureId, ProviderKind kind);
    List<ProfessionalOffer> lockCalendar(UUID operatorId);
    void appendEvent(ProfessionalOfferEvent event);
    List<ProfessionalOfferEvent> history(UUID offerId);
}
