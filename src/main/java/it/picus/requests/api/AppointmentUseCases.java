package it.picus.requests.api;

import java.util.List;
import java.util.UUID;

public interface AppointmentUseCases {
    AppointmentResult create(UUID requestId, CreateAppointmentCommand command);
    AppointmentResult updateDetails(UUID appointmentId, long expectedVersion, AppointmentDetails details);
    AppointmentView confirm(UUID appointmentId, long expectedVersion);
    AppointmentResult publish(UUID appointmentId, long expectedVersion);
    AppointmentResult getForBanco(UUID appointmentId);
    List<AppointmentView> listForBanco();
    AppointmentView getAssigned(UUID appointmentId);
    List<AppointmentView> listAssigned();
    PublishedAppointmentView getPublished(UUID appointmentId);
    List<PublishedAppointmentView> listPublishedMine();
    AppointmentChangeView signalChange(UUID appointmentId, long expectedVersion, AppointmentChangeType type, AppointmentChangeReason reason);
    List<AppointmentChangeView> listChangesForBanco(UUID appointmentId);
    List<AppointmentChangeView> listMyChanges(UUID appointmentId);
    AppointmentResult reviseForChange(UUID changeId, long expectedChangeVersion, long expectedAppointmentVersion, AppointmentDetails details);
    AppointmentChangeView dismissChange(UUID changeId, long expectedVersion, ChangeDecisionReason reason);
}
