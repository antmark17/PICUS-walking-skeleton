package it.picus.catalog.application;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class CatalogClockConfiguration {

    @Bean("catalogClock")
    public Clock catalogClock() {

        return Clock.systemUTC();
    }
}