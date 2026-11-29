package it.picus.requests.api;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Proiezione riservata alla OPT richiedente, solo per versioni gia pubblicate. */
public record PublishedAppointmentView(UUID id, UUID requestId, String measureName, AppointmentDetails details,
        Optional<String> municipalityName, String zoneId, AppointmentStatus status, long version, Instant publishedAt,
        Optional<AppointmentClosureView> closure) {}
