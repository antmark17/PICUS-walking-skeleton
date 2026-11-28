package it.picus.requests.domain;

import it.picus.matching.api.*;
import java.time.LocalDate;
import java.util.*;

public interface AppointmentRepository {
    Appointment save(Appointment appointment);
    Optional<Appointment> findById(UUID id);
    Optional<Appointment> findByIdForUpdate(UUID id);
    Optional<Appointment> findActive(UUID requestId);
    List<Appointment> findAll();
    List<Appointment> findAssigned(ProposalRecipient recipient);
    List<Appointment> findPublishedForOpt(UUID organizationId);
    List<Appointment> findActiveForProvider(ProviderKey provider);
    List<Appointment> findForRequest(UUID requestId);
    List<Appointment> findPerformed(Set<ProviderKind> kinds, UUID providerId, LocalDate fromInclusive, LocalDate toExclusive);
    AppointmentChangeRequest saveChange(AppointmentChangeRequest change);
    Optional<AppointmentChangeRequest> findChange(UUID id);
    Optional<AppointmentChangeRequest> findChangeForUpdate(UUID id);
    List<AppointmentChangeRequest> findChanges(UUID appointmentId);
    List<AppointmentChangeRequest> findOpenChangesForRequest(UUID requestId);
    List<AppointmentChangeRequest> findChangesForRequest(UUID requestId);
}
