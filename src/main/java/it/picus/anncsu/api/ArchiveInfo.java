package it.picus.anncsu.api;

import java.time.Instant;

public record ArchiveInfo(
        boolean available,
        String datasetDate,
        Instant importedAt,
        long municipalities,
        long streets,
        long civicAccesses,
        long accessesWithCoordinates,
        String license,
        String attribution) {

    public static ArchiveInfo unavailable() {
        return new ArchiveInfo(false, null, null, 0, 0, 0, 0, null, null);
    }
}
