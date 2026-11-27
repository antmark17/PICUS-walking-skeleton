package it.picus.reporting.application;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
public class ReportingClockConfiguration {

    @Bean("reportingClock")
    public Clock reportingClock() {
        return Clock.systemUTC();
    }
}