package it.picus.requests.api;

import java.util.UUID;

/** Comandi riservati al Banco; la conferma prestazione e distinta dalla conferma dei dettagli. */
public interface RequestLifecycleUseCases {
    RequestLifecycleView getForBanco(UUID requestId);
    RequestView confirmPerformed(UUID appointmentId, long expectedVersion, boolean operationalVerificationConfirmed);
    AppointmentView cancelAppointment(UUID appointmentId, long expectedVersion, LifecycleReason reason);
    RequestView replaceProvider(UUID requestId, LifecycleExpectation expected, LifecycleReason reason);
    RequestView cancelRequest(UUID requestId, LifecycleExpectation expected, LifecycleReason reason);
    RequestView rejectRequest(UUID requestId, LifecycleExpectation expected, LifecycleReason reason, boolean alternativesReviewed);
}
