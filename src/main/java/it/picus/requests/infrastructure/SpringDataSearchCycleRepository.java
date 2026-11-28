package it.picus.requests.infrastructure;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SpringDataSearchCycleRepository extends JpaRepository<SearchCycleEntity, UUID> {}
