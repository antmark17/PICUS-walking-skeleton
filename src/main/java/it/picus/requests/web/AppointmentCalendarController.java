package it.picus.requests.web;

import it.picus.requests.api.*;
import it.picus.requests.application.AppointmentCalendar;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;

/**
 * US-INT-03: download .ics. L'autorizzazione e quella delle letture esistenti; il download non
 * modifica l'appuntamento.
 */
@Controller
public class AppointmentCalendarController {
    private final AppointmentUseCases appointments;

    public AppointmentCalendarController(AppointmentUseCases appointments) {
        this.appointments = appointments;
    }

    @GetMapping("/banco/appointments/{id}/calendar.ics")
    public ResponseEntity<byte[]> forBanco(@PathVariable UUID id) {
        return export(appointments.getForBanco(id).appointment());
    }

    @GetMapping("/operator/appointments/{id}/calendar.ics")
    public ResponseEntity<byte[]> forOperator(@PathVariable UUID id) {
        return export(appointments.getAssigned(id));
    }

    @GetMapping("/opt/appointments/{id}/calendar.ics")
    public ResponseEntity<byte[]> forOpt(@PathVariable UUID id) {
        // L'OPT puo essere la richiedente (versione pubblicata) oppure l'erogatrice assegnata.
        try {
            var published = appointments.getPublished(id);
            return file(published.id(), published.version(), published.measureName(), published.details(),
                    published.municipalityName(), published.zoneId(), published.status());
        } catch (AppointmentNotFoundException notRequester) {
            return export(appointments.getAssigned(id));
        }
    }

    private ResponseEntity<byte[]> export(AppointmentView a) {
        return file(a.id(), a.version(), a.measureName(), a.details(), a.municipalityName(), a.zoneId(), a.status());
    }

    private ResponseEntity<byte[]> file(UUID id, long version, String measure, AppointmentDetails details,
            Optional<String> municipality, String zone, AppointmentStatus status) {
        if (status != AppointmentStatus.CONFIRMED && status != AppointmentStatus.PUBLISHED) {
            throw new AppointmentNotFoundException();
        }
        String body = AppointmentCalendar.write(id, version, measure, details,
                municipality.map(name -> new it.picus.web.PicusUi().municipality(name)).orElse(null), ZoneId.of(zone), Instant.now());
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, "text/calendar; charset=UTF-8")
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename("picus-appuntamento-" + details.date() + ".ics").build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(body.getBytes(StandardCharsets.UTF_8));
    }

    @ExceptionHandler(AppointmentNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public void missing() {}
}
