package it.picus.catalog.infrastructure;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface SpringDataMeasureRepository
        extends JpaRepository<MeasureEntity, UUID> {

    Optional<MeasureEntity> findByNameKey(
            String nameKey
    );

    List<MeasureEntity> findAllByOrderByNameKeyAscIdAsc();

    List<MeasureEntity> findByActiveTrueOrderByNameKeyAscIdAsc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select m from MeasureEntity m
            order by m.id
            """)
    List<MeasureEntity> findAllForActivationObservation();
}