package it.picus.requests.application;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class ProposalConfiguration {
    @Bean("proposalClock") Clock proposalClock() { return Clock.systemUTC(); }
}
