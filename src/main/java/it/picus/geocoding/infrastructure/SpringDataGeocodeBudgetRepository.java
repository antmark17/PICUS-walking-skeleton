package it.picus.geocoding.infrastructure;

import java.time.LocalDate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface SpringDataGeocodeBudgetRepository extends JpaRepository<GeocodeBudgetEntity, LocalDate> {
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update GeocodeBudgetEntity b set b.used = b.used + 1 where b.day = :day and b.used < :limit")
    int increment(@Param("day") LocalDate day, @Param("limit") int limit);
}
