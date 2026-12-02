package it.picus.providers.infrastructure;

import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SpringDataProfessionalOfferEventRepository extends JpaRepository<ProfessionalOfferEventEntity, UUID> {
    List<ProfessionalOfferEventEntity> findByOfferIdOrderByOfferVersionAsc(UUID offerId);
}
