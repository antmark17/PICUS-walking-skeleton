package it.picus.providers.infrastructure;

import it.picus.providers.api.ProviderOfferStatus;
import it.picus.providers.domain.*;
import java.util.*;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.LockModeType;

@Repository
@Transactional(readOnly = true)
public class JpaProviderOfferRepositoryAdapter implements ProviderOfferRepository {
    private final SpringDataProviderOfferRepository offers;
    private final SpringDataOfferEventRepository events;
    @PersistenceContext private EntityManager entityManager;
    public JpaProviderOfferRepositoryAdapter(SpringDataProviderOfferRepository offers, SpringDataOfferEventRepository events) {
        this.offers = offers; this.events = events;
    }
    @Override @Transactional public ProviderOffer save(ProviderOffer offer) {
        return offers.saveAndFlush(ProviderOfferEntity.from(offer)).toDomain();
    }
    @Override public Optional<ProviderOffer> findById(UUID id) { return offers.findById(id).map(ProviderOfferEntity::toDomain); }
    @Override @Transactional(propagation = Propagation.MANDATORY)
    public Optional<ProviderOffer> findByIdForUpdate(UUID id) {
        return offers.findLocked(id).map(entity -> {
            entityManager.refresh(entity, LockModeType.PESSIMISTIC_WRITE);
            return entity.toDomain();
        });
    }
    @Override public Optional<ProviderOffer> findByOrganizationIdAndMeasureId(UUID organizationId, UUID measureId) {
        return offers.findByOrganizationIdAndMeasureId(organizationId, measureId).map(ProviderOfferEntity::toDomain);
    }
    @Override public List<ProviderOffer> findByOrganizationId(UUID organizationId) {
        return offers.findByOrganizationIdOrderByIdAsc(organizationId).stream().map(ProviderOfferEntity::toDomain).toList();
    }
    @Override public List<ProviderOffer> findAll() {
        return offers.findAllByOrderByOrganizationIdAscIdAsc().stream().map(ProviderOfferEntity::toDomain).toList();
    }
    @Override public List<ProviderOffer> findApprovedByMeasure(UUID measureId) {
        return offers.findByMeasureIdAndStatusOrderByOrganizationIdAscIdAsc(measureId, ProviderOfferStatus.APPROVED)
                .stream().map(ProviderOfferEntity::toDomain).toList();
    }
    @Override @Transactional public void appendEvent(ProviderOfferEvent event) {
        events.saveAndFlush(new ProviderOfferEventEntity(event));
    }
    @Override public List<ProviderOfferEvent> history(UUID offerId) {
        return events.findByOfferIdOrderByOfferVersionAsc(offerId).stream().map(ProviderOfferEventEntity::toDomain).toList();
    }
}
