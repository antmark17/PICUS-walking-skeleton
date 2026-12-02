package it.picus.requests.api;

import java.time.Instant;

public record AppointmentClosureView(Instant recordedAt, LifecycleReason reason) {}
