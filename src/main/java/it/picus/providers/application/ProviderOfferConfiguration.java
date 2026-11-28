package it.picus.providers.application;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class ProviderOfferConfiguration {
    @Bean("providerOfferClock") Clock providerOfferClock() { return Clock.systemUTC(); }
}
