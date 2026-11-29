package it.picus.requests.web;

import it.picus.providers.api.DeliveryMode;
import it.picus.requests.domain.RequestStatus;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.util.LinkedMultiValueMap;
import static org.junit.jupiter.api.Assertions.*;

class OptFormsTest {
    @Test void intervalsAndExceptionsBecomeG2Command() {
        var p=new LinkedMultiValueMap<String,String>();
        UUID measure=UUID.randomUUID(); p.add("measureId",measure.toString());p.add("remote","true");
        p.add("day","MONDAY");p.add("start","09:00");p.add("end","12:00");
        p.add("day","THURSDAY");p.add("start","13:00");p.add("end","15:00");
        p.add("from","2026-12-01T09:00");p.add("to","2026-12-01T11:00");
        var command=OptOfferController.OfferForm.parse(p).command();
        assertEquals(measure,command.measureId());assertTrue(command.modes().contains(DeliveryMode.REMOTE));
        assertEquals(2,command.availability().size());assertEquals(DayOfWeek.THURSDAY,command.availability().get(1).day());
        assertEquals(1,command.unavailability().size());
    }
    @Test void invalidWeekIntervalIsRejected() {
        var p=new LinkedMultiValueMap<String,String>(); p.add("measureId",UUID.randomUUID().toString());
        p.add("day","MONDAY");p.add("start","12:00");p.add("end","09:00");
        assertThrows(IllegalArgumentException.class,()->OptOfferController.OfferForm.parse(p).command());
    }
    @Test void optionalCountsStayNullAndVersionIsNotInvented(){
        var f=OptStatisticsController.StatisticsForm.empty(LocalDate.of(2026,11,28));
        var counts=f.toStatistics();assertNull(counts.minors());assertNull(counts.adults18To64());assertNull(counts.seniors65Plus());assertNull(counts.familyUnits());assertNull(f.version());
    }
    @Test void requestLabelsDoNotExposeInternalPhases(){
        assertEquals("In programmazione",OptRequestController.statusLabel(RequestStatus.DA_VALUTARE));
        assertEquals("In programmazione",OptRequestController.statusLabel(RequestStatus.IN_ELABORAZIONE));
        assertEquals("Completata",OptRequestController.statusLabel(RequestStatus.COMPLETATA));
        assertEquals("Annullata",OptRequestController.statusLabel(RequestStatus.ANNULLATA));
        assertEquals("Rifiutata",OptRequestController.statusLabel(RequestStatus.RIFIUTATA));
    }
}
