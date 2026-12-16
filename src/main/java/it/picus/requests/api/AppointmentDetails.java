package it.picus.requests.api;

import it.picus.providers.api.DeliveryMode;
import java.net.URI;
import java.time.*;
import java.util.Locale;

/** L'ora finale puo essere null. Il referente e un contatto professionale, non l'assistito. */
public record AppointmentDetails(LocalDate date, LocalTime startTime, LocalTime endTime, DeliveryMode mode,
        String municipalityCode, String venue, String contactName, String contactPhone, String videoUrl,
        AppointmentPosition position) {
    /** Appuntamento senza posizione geografica: indirizzo manuale o da remoto. */
    public AppointmentDetails(LocalDate date, LocalTime startTime, LocalTime endTime, DeliveryMode mode,
            String municipalityCode, String venue, String contactName, String contactPhone, String videoUrl) {
        this(date, startTime, endTime, mode, municipalityCode, venue, contactName, contactPhone, videoUrl, null);
    }
    public AppointmentDetails {
        if (date == null || startTime == null || mode == null) throw new IllegalArgumentException("Data, ora e modalita obbligatorie");
        if (endTime != null && !endTime.isAfter(startTime)) throw new IllegalArgumentException("La fine deve seguire l'inizio nello stesso giorno");
        if (mode == DeliveryMode.IN_PERSON) {
            municipalityCode = text(municipalityCode, "Comune", 32).toUpperCase(Locale.ROOT);
            venue = text(venue, "Luogo", 255);
            contactName = text(contactName, "Referente", 120);
            contactPhone = text(contactPhone, "Telefono del referente", 32);
            long digits = contactPhone.chars().filter(Character::isDigit).count();
            if (!contactPhone.matches("\\+?[0-9][0-9 ()-]*") || digits < 7 || digits > 15) throw new IllegalArgumentException("Telefono professionale non valido");
            videoUrl = "";
        } else {
            videoUrl = text(videoUrl, "Link video HTTPS", 2048);
            try {
                URI uri = URI.create(videoUrl);
                if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null
                        || uri.getPort() == 0 || uri.getPort() > 65535) throw new IllegalArgumentException();
            } catch (IllegalArgumentException invalid) { throw new IllegalArgumentException("Link video HTTPS non valido"); }
            municipalityCode = ""; venue = ""; contactName = ""; contactPhone = ""; position = null;
        }
    }
    private static String text(String value, String label, int length) {
        if (value == null || value.isBlank() || value.strip().length() > length) throw new IllegalArgumentException(label + " obbligatorio, massimo " + length + " caratteri");
        return value.strip();
    }
}
