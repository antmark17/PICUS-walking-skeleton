package it.picus.catalog.infrastructure;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SpringDataMeasureRepository extends JpaRepository<MeasureEntity, UUID> {
    Optional<MeasureEntity> findByNameKey(String nameKey);
    List<MeasureEntity> findAllByOrderByNameKeyAscIdAsc();
    List<MeasureEntity> findByActiveTrueOrderByNameKeyAscIdAsc();
}
