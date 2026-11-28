package it.picus.providers.infrastructure;

import java.util.List;
import java.util.UUID;
import org.springframework.data.repository.Repository;

/** Le entity evento sono Persistable sempre nuove: nessun merge di righe storiche. */
public interface SpringDataOfferEventRepository extends Repository<ProviderOfferEventEntity, UUID> {
    ProviderOfferEventEntity saveAndFlush(ProviderOfferEventEntity event);
    List<ProviderOfferEventEntity> findByOfferIdOrderByOfferVersionAsc(UUID offerId);
}
