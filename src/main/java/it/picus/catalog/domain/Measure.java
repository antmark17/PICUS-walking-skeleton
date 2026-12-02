package it.picus.catalog.domain;

import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

public record Measure(UUID id, String name, String description, boolean active,
                      boolean remoteAllowed, Long version) {
    public Measure {
        Objects.requireNonNull(id, "id");
        name = text(name, "Nome", 120);
        description = text(description, "Descrizione", 2000);
        if (version != null && version < 0) {
            throw new IllegalArgumentException("Versione non valida");
        }
    }

    public static Measure create(String name, String description, boolean remoteAllowed) {
        return new Measure(UUID.randomUUID(), name, description, true, remoteAllowed, null);
    }

    public String nameKey() {
        return name.toLowerCase(Locale.ROOT);
    }

    public Measure withDetails(String name, String description, boolean remoteAllowed) {
        return new Measure(id, name, description, active, remoteAllowed, version);
    }

    public Measure withActive(boolean active) {
        return new Measure(id, name, description, active, remoteAllowed, version);
    }

    private static String text(String value, String field, int maxLength) {
        if (value == null || value.isBlank() || value.strip().length() > maxLength) {
            throw new IllegalArgumentException(field + " obbligatorio, massimo " + maxLength + " caratteri");
        }
        return value.strip();
    }
}
