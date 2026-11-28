package it.picus.matching.application;

import it.picus.matching.domain.ProviderRankingPolicy;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class MatchingConfiguration {
    @Bean ProviderRankingPolicy providerRankingPolicy() { return new ProviderRankingPolicy(); }
    @Bean("matchingClock") Clock matchingClock() { return Clock.systemUTC(); }
}
