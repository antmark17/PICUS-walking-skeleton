package it.picus.requests.application;

import it.picus.requests.api.*;
import java.time.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import static org.mockito.Mockito.when;

abstract class AbstractLifecycleScenario extends AbstractAppointmentScenario {
    @Autowired protected RequestLifecycleUseCases lifecycle;
    @MockitoBean(name = "appointmentClock") protected Clock clock;
    protected final AtomicReference<Instant> time = new AtomicReference<>();
    @BeforeEach void configureClock() {
        time.set(day.minusDays(1).atStartOfDay(ZoneId.of("Europe/Rome")).toInstant());
        when(clock.instant()).thenAnswer(call -> time.get());
    }
    protected AppointmentView published() {
        banco(); var pending = create(first, remote(10, 11)).appointment();
        optB(); var confirmed = appointments.confirm(pending.id(), pending.version());
        banco(); return appointments.publish(confirmed.id(), confirmed.version()).appointment();
    }
    protected void afterAppointment() { atTime(12, 0); }
    protected void atTime(int hour, int minute) { time.set(day.atTime(hour, minute).atZone(ZoneId.of("Europe/Rome")).toInstant()); }
    protected LifecycleExpectation expected() { banco(); return lifecycle.getForBanco(first.requestId()).expectation(); }
}
