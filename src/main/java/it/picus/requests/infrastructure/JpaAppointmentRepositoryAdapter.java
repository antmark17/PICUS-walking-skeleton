package it.picus.requests.infrastructure;

import it.picus.matching.api.*;
import it.picus.requests.api.AppointmentChangeStatus;
import it.picus.requests.domain.*;
import jakarta.persistence.*;
import java.util.*;
import java.time.LocalDate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.*;

@Repository
@Transactional(readOnly = true)
public class JpaAppointmentRepositoryAdapter implements AppointmentRepository {
    private final SpringDataAppointmentRepository appointments;
    private final SpringDataAppointmentChangeRepository changes;
    @PersistenceContext private EntityManager entityManager;
    public JpaAppointmentRepositoryAdapter(SpringDataAppointmentRepository appointments, SpringDataAppointmentChangeRepository changes) {
        this.appointments = appointments; this.changes = changes;
    }
    @Override @Transactional public Appointment save(Appointment appointment) { return appointments.saveAndFlush(AppointmentEntity.from(appointment)).toDomain(); }
    @Override public Optional<Appointment> findById(UUID id) { return appointments.findById(id).map(AppointmentEntity::toDomain); }
    @Override @Transactional(propagation = Propagation.MANDATORY) public Optional<Appointment> findByIdForUpdate(UUID id) {
        return appointments.findLocked(id).map(entity -> { entityManager.refresh(entity, LockModeType.PESSIMISTIC_WRITE); return entity.toDomain(); });
    }
    @Override public Optional<Appointment> findActive(UUID requestId) { return appointments.findByActiveRequestId(requestId).map(AppointmentEntity::toDomain); }
    @Override public List<Appointment> findAll() { return appointments.findAllByOrderByStartsAtAscIdAsc().stream().map(AppointmentEntity::toDomain).toList(); }
    @Override public List<Appointment> findAssigned(ProposalRecipient recipient) {
        return appointments.findByRecipientTypeAndRecipientIdOrderByStartsAtAscIdAsc(recipient.type(), recipient.id()).stream().map(AppointmentEntity::toDomain).toList();
    }
    @Override public List<Appointment> findPublishedForOpt(UUID organizationId) {
        return appointments.findByRequestingOptIdAndPublishedAtIsNotNullOrderByStartsAtAscIdAsc(organizationId).stream().map(AppointmentEntity::toDomain).toList();
    }
    @Override public List<Appointment> findActiveForProvider(ProviderKey provider) {
        return appointments.findByProviderKindAndProviderIdAndActiveRequestIdIsNotNullOrderByStartsAtAscIdAsc(provider.kind(), provider.id())
                .stream().map(AppointmentEntity::toDomain).toList();
    }
    @Override public List<Appointment> findForRequest(UUID requestId) {
        return appointments.findByRequestIdOrderByStartsAtAscIdAsc(requestId).stream().map(AppointmentEntity::toDomain).toList();
    }
    @Override public List<Appointment> findPerformed(Set<ProviderKind> kinds, UUID providerId, LocalDate fromInclusive, LocalDate toExclusive) {
        if (kinds.isEmpty()) return List.of();
        return appointments.findPerformed(kinds, providerId, fromInclusive, toExclusive).stream().map(AppointmentEntity::toDomain).toList();
    }
    @Override @Transactional public AppointmentChangeRequest saveChange(AppointmentChangeRequest change) {
        return changes.saveAndFlush(AppointmentChangeEntity.from(change)).toDomain();
    }
    @Override public Optional<AppointmentChangeRequest> findChange(UUID id) { return changes.findById(id).map(AppointmentChangeEntity::toDomain); }
    @Override @Transactional(propagation = Propagation.MANDATORY) public Optional<AppointmentChangeRequest> findChangeForUpdate(UUID id) {
        return changes.findLocked(id).map(entity -> { entityManager.refresh(entity, LockModeType.PESSIMISTIC_WRITE); return entity.toDomain(); });
    }
    @Override public List<AppointmentChangeRequest> findChanges(UUID id) {
        return changes.findByAppointmentIdOrderByCreatedAtAscIdAsc(id).stream().map(AppointmentChangeEntity::toDomain).toList();
    }
    @Override public List<AppointmentChangeRequest> findOpenChangesForRequest(UUID id) {
        return changes.findByRequestIdAndStatusOrderByCreatedAtAscIdAsc(id, AppointmentChangeStatus.OPEN).stream().map(AppointmentChangeEntity::toDomain).toList();
    }
    @Override public List<AppointmentChangeRequest> findChangesForRequest(UUID id) {
        return changes.findByRequestIdOrderByCreatedAtAscIdAsc(id).stream().map(AppointmentChangeEntity::toDomain).toList();
    }
}
