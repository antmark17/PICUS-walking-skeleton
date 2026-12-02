package it.picus.requests.application;

import it.picus.requests.domain.AppointmentSchedulingPolicy;
import java.time.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;

@Configuration(proxyBeanMethods = false)
public class AppointmentConfiguration {
    @Bean("appointmentClock") Clock appointmentClock() { return Clock.systemUTC(); }
    @Bean("appointmentZone") ZoneId appointmentZone(@Value("${picus.appointments.zone:Europe/Rome}") String zone) { return ZoneId.of(zone); }
    @Bean AppointmentSchedulingPolicy appointmentSchedulingPolicy() { return new AppointmentSchedulingPolicy(); }
}
