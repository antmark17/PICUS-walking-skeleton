package it.picus.providers.infrastructure;

import it.picus.matching.api.ProviderKind;
import it.picus.providers.api.ProviderOfferStatus;
import it.picus.providers.domain.*;
import jakarta.persistence.*;
import java.util.*;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.*;

@Repository
@Transactional(readOnly = true)
public class JpaProfessionalOfferRepositoryAdapter implements ProfessionalOfferRepository {
    private final SpringDataProfessionalOfferRepository offers;
    private final SpringDataProfessionalOfferEventRepository events;
    @PersistenceContext private EntityManager entityManager;
    public JpaProfessionalOfferRepositoryAdapter(SpringDataProfessionalOfferRepository offers,
            SpringDataProfessionalOfferEventRepository events) { this.offers = offers; this.events = events; }
    @Override @Transactional public ProfessionalOffer save(ProfessionalOffer offer) {
        return offers.saveAndFlush(ProfessionalOfferEntity.from(offer)).toDomain();
    }
    @Override public Optional<ProfessionalOffer> findById(UUID id) { return offers.findById(id).map(ProfessionalOfferEntity::toDomain); }
    @Override @Transactional(propagation = Propagation.MANDATORY) public Optional<ProfessionalOffer> findByIdForUpdate(UUID id) {
        return offers.findLocked(id).map(entity -> { entityManager.refresh(entity, LockModeType.PESSIMISTIC_WRITE); return entity.toDomain(); });
    }
    @Override public Optional<ProfessionalOffer> findByKindAndOperatorIdAndMeasureId(ProviderKind kind, UUID operatorId, UUID measureId) {
        return offers.findByKindAndOperatorIdAndMeasureId(kind, operatorId, measureId).map(ProfessionalOfferEntity::toDomain);
    }
    @Override public List<ProfessionalOffer> findByOperatorId(UUID operatorId) {
        return offers.findByOperatorIdOrderByKindAscMeasureIdAsc(operatorId).stream().map(ProfessionalOfferEntity::toDomain).toList();
    }
    @Override public List<ProfessionalOffer> findAll() {
        return offers.findAllByOrderByKindAscOperatorIdAscMeasureIdAsc().stream().map(ProfessionalOfferEntity::toDomain).toList();
    }
    @Override public List<ProfessionalOffer> findApprovedByMeasureAndKind(UUID measureId, ProviderKind kind) {
        return offers.findByMeasureIdAndKindAndStatusOrderByOperatorIdAsc(measureId, kind, ProviderOfferStatus.APPROVED)
                .stream().map(ProfessionalOfferEntity::toDomain).toList();
    }
    @Override @Transactional(propagation = Propagation.MANDATORY) public List<ProfessionalOffer> lockCalendar(UUID operatorId) {
        return offers.lockCalendar(operatorId).stream().map(entity -> {
            entityManager.refresh(entity, LockModeType.PESSIMISTIC_WRITE); return entity.toDomain();
        }).toList();
    }
    @Override @Transactional public void appendEvent(ProfessionalOfferEvent event) {
        events.saveAndFlush(new ProfessionalOfferEventEntity(event));
    }
    @Override public List<ProfessionalOfferEvent> history(UUID offerId) {
        return events.findByOfferIdOrderByOfferVersionAsc(offerId).stream().map(ProfessionalOfferEventEntity::toDomain).toList();
    }
}
