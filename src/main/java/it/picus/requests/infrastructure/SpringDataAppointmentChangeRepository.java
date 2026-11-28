package it.picus.requests.infrastructure;

import it.picus.requests.api.AppointmentChangeStatus;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface SpringDataAppointmentChangeRepository extends JpaRepository<AppointmentChangeEntity, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from AppointmentChangeEntity c where c.id=:id")
    Optional<AppointmentChangeEntity> findLocked(@Param("id") UUID id);
    List<AppointmentChangeEntity> findByAppointmentIdOrderByCreatedAtAscIdAsc(UUID id);
    List<AppointmentChangeEntity> findByRequestIdAndStatusOrderByCreatedAtAscIdAsc(UUID id, AppointmentChangeStatus status);
    List<AppointmentChangeEntity> findByRequestIdOrderByCreatedAtAscIdAsc(UUID id);
}
