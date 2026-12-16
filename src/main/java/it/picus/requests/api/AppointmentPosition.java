package it.picus.requests.api;

/**
 * Punto del luogo di un appuntamento in presenza, scelto dal Banco.
 *
 * @param approximate il punto rappresenta la strada o la zona, non l'ingresso
 */
public record AppointmentPosition(double latitude, double longitude, boolean approximate) {
    public AppointmentPosition {
        if (!(latitude >= -90 && latitude <= 90) || !(longitude >= -180 && longitude <= 180)) {
            throw new IllegalArgumentException("Coordinate non valide");
        }
    }

    /** Campi del form: nessuna coordinata significa nessuna posizione; una sola e un errore. */
    public static AppointmentPosition parse(String latitude, String longitude, String approximate) {
        boolean hasLatitude = latitude != null && !latitude.isBlank();
        boolean hasLongitude = longitude != null && !longitude.isBlank();
        if (!hasLatitude && !hasLongitude) return null;
        if (!hasLatitude || !hasLongitude) throw new IllegalArgumentException("Coordinate incomplete");
        return new AppointmentPosition(Double.parseDouble(latitude.strip()), Double.parseDouble(longitude.strip()),
                Boolean.parseBoolean(approximate));
    }
}
