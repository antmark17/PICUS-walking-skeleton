package it.picus.integration;

import it.picus.requests.api.*;
import it.picus.identity.infrastructure.persistence.OperatorAccountService;
import it.picus.operators.api.DemoOperatorIds;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.ActiveProfiles;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "PICUS_DEMO_PASSWORD=password-sintetica-scenari-v36",
        "spring.datasource.url=jdbc:h2:mem:picus-showcase-operator-test;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "picus.showcase.operator.scenarios=true"
})
@ActiveProfiles({"integrated-demo", "showcase"})
class ShowcaseOperatorScenariosTest {
    @Autowired ShowcaseDataset dataset;
    @Autowired UserDetailsService users;
    @Autowired ProposalUseCases proposals;
    @Autowired AppointmentUseCases appointments;
    @Autowired RequestUseCases requests;
    @Autowired OperatorAccountService accounts;

    @Test void enrichmentUsesEligibleAccountsAndIsIdempotent() {
        try {
            assertTrue(accounts.findByOperatorId(DemoOperatorIds.EXTERNAL_OPT).isEmpty());
            for (String user : Set.of("operator_internal", "operator_external")) {
                as(user);
                var incoming = proposals.listIncoming();
                assertTrue(incoming.stream().filter(p -> p.status() == ProposalStatus.PENDING).count() >= 2);
                assertTrue(incoming.stream().anyMatch(p -> p.status() == ProposalStatus.DECLINED));
                assertTrue(incoming.stream().anyMatch(p -> p.status() == ProposalStatus.WITHDRAWN));
                var states = appointments.listAssigned().stream().map(a -> a.status()).collect(Collectors.toSet());
                assertTrue(states.containsAll(Set.of(AppointmentStatus.PENDING_CONFIRMATION, AppointmentStatus.CANCELLED)));
            }
            as("banco");
            var requestIds = requests.listForBanco().stream().map(r -> r.id()).collect(Collectors.toSet());
            var appointmentIds = appointments.listForBanco().stream().map(a -> a.id()).collect(Collectors.toSet());
            dataset.run(new DefaultApplicationArguments(new String[0]));
            as("banco");
            assertEquals(requestIds, requests.listForBanco().stream().map(r -> r.id()).collect(Collectors.toSet()));
            assertEquals(appointmentIds, appointments.listForBanco().stream().map(a -> a.id()).collect(Collectors.toSet()));
        } finally { SecurityContextHolder.clearContext(); }
    }

    private void as(String name) {
        var user = users.loadUserByUsername(name);
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(user, null, user.getAuthorities()));
        SecurityContextHolder.setContext(context);
    }
}
