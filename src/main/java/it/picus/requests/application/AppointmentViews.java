package it.picus.requests.application;

import it.picus.requests.api.*;
import it.picus.requests.domain.*;
import java.util.Optional;

final class AppointmentViews {
    private AppointmentViews() {}
    static AppointmentView full(Appointment value) {
        return new AppointmentView(value.id(), value.requestId(), value.acceptedProposalId(), value.provider(), value.recipient(),
                value.measureId(), value.measureName(), value.details(), Optional.ofNullable(value.municipalityName()), value.zoneId(),
                value.status(), value.version(), Optional.ofNullable(value.predecessorId()), value.createdAt(),
                Optional.ofNullable(value.confirmedAt()), Optional.ofNullable(value.publishedAt()),
                Optional.ofNullable(value.closure()).map(closure -> new AppointmentClosureView(closure.recordedAt(), closure.reason())));
    }
    static PublishedAppointmentView published(Appointment value) {
        return new PublishedAppointmentView(value.id(), value.requestId(), value.measureName(), value.details(),
                Optional.ofNullable(value.municipalityName()), value.zoneId(), value.status(), value.version(), value.publishedAt(),
                Optional.ofNullable(value.closure()).map(closure -> new AppointmentClosureView(closure.recordedAt(), closure.reason())));
    }
    static AppointmentChangeView change(AppointmentChangeRequest value) {
        return new AppointmentChangeView(value.id(), value.appointmentId(), value.type(), value.reason(), value.status(), value.version(),
                value.createdAt(), Optional.ofNullable(value.decidedAt()), Optional.ofNullable(value.decisionReason()));
    }
}
