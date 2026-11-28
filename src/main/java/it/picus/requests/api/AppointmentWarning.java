package it.picus.requests.api;

import java.util.Optional;
import java.util.UUID;

public record AppointmentWarning(Code code, Optional<UUID> otherAppointmentId) {
    public enum Code { PROVIDER_OVERLAP, POSSIBLE_OVERLAP_END_UNKNOWN, END_TIME_UNSPECIFIED }
}
