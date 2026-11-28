package it.picus.territory.domain;

import java.util.Locale;

public record Municipality(String code, String name) {
    public Municipality {
        code = canonicalCode(code);
        if (name == null || name.isBlank() || name.strip().length() > 120) {
            throw new IllegalArgumentException("Nome comune obbligatorio, massimo 120 caratteri");
        }
        name = name.strip();
    }

    public static String canonicalCode(String code) {
        if (code == null) throw new IllegalArgumentException("Codice comune obbligatorio");
        String normalized = code.strip().toUpperCase(Locale.ROOT);
        if (!normalized.matches("[A-Z0-9][A-Z0-9_-]{0,31}")) {
            throw new IllegalArgumentException("Codice comune non valido");
        }
        return normalized;
    }
}
