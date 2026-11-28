package it.picus.requests.api;

import java.util.UUID;

/** Il riferimento all'incarico e un token da verificare, non determina provider o destinatario. */
public record CreateAppointmentCommand(UUID expectedAssignmentId, AppointmentDetails details) {}
