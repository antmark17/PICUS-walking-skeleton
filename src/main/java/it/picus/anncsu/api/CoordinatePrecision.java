package it.picus.anncsu.api;

/**
 * Accuracy declared by the Comune for an ANNCSU access (field METODO of the open dataset).
 * Source: ISTAT, "Specifiche tecniche ANNCSU".
 */
public enum CoordinatePrecision {
    SURVEYED_UNDER_5M(1, 5, "Rilevazione strumentale sul campo, accuratezza < 5 m"),
    SURVEYED_5M_OR_MORE(2, null, "Rilevazione strumentale sul campo, accuratezza >= 5 m"),
    DERIVED_UNDER_5M(3, 5, "Derivazione da base dati territoriale, accuratezza stimata < 5 m"),
    DERIVED_5M_OR_MORE(4, null, "Derivazione da base dati territoriale, accuratezza stimata >= 5 m"),
    PORTAL_AUTOMATIC(5, null, "Derivazione automatica del Portale per i Comuni, accuratezza non dichiarata");

    private final int anncsuMethod;
    private final Integer maxErrorMeters;
    private final String description;

    CoordinatePrecision(int anncsuMethod, Integer maxErrorMeters, String description) {
        this.anncsuMethod = anncsuMethod;
        this.maxErrorMeters = maxErrorMeters;
        this.description = description;
    }

    public int anncsuMethod() { return anncsuMethod; }

    /** Declared upper bound of the error in metres, or {@code null} when the source declares none. */
    public Integer maxErrorMeters() { return maxErrorMeters; }

    public String description() { return description; }

    /** Lower value = better. Declared-accuracy surveys first, then derived, then portal-automatic. */
    public int quality() {
        return switch (this) {
            case SURVEYED_UNDER_5M -> 0;
            case DERIVED_UNDER_5M -> 1;
            case SURVEYED_5M_OR_MORE -> 2;
            case DERIVED_5M_OR_MORE -> 3;
            case PORTAL_AUTOMATIC -> 4;
        };
    }

    public static CoordinatePrecision fromMethod(int method) {
        for (CoordinatePrecision p : values()) {
            if (p.anncsuMethod == method) return p;
        }
        return null;
    }
}
