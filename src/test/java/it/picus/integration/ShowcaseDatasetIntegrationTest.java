package it.picus.integration;

import it.picus.catalog.api.CatalogUseCases;
import it.picus.territory.api.TerritoryUseCases;
import it.picus.providers.api.ProviderOfferUseCases;
import it.picus.providers.api.ProfessionalOfferUseCases;
import it.picus.requests.api.AppointmentUseCases;
import it.picus.requests.api.RequestUseCases;
import it.picus.requests.api.AppointmentStatus;
import it.picus.requests.domain.RequestStatus;
import it.picus.reporting.api.QuarterlyReportUseCases;
import it.picus.reporting.api.OptStatisticsUseCases;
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
        "PICUS_DEMO_PASSWORD=password-sintetica-showcase",
        "spring.datasource.url=jdbc:h2:mem:picus-showcase-test;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@ActiveProfiles({"integrated-demo", "showcase"})
class ShowcaseDatasetIntegrationTest {
    @Autowired ShowcaseDataset dataset;
    @Autowired UserDetailsService users;
    @Autowired RequestUseCases requests;
    @Autowired AppointmentUseCases appointments;
    @Autowired CatalogUseCases catalog;
    @Autowired TerritoryUseCases territory;
    @Autowired ProviderOfferUseCases offers;
    @Autowired ProfessionalOfferUseCases professionals;
    @Autowired QuarterlyReportUseCases reports;
    @Autowired OptStatisticsUseCases statistics;

    @Test void seedUsesRealFlowsAndDoesNotDuplicateOnRestart() {
        try {
            as("banco");
            assertEquals(25, requests.listForBanco().size());
            assertEquals(Set.of(RequestStatus.DA_VALUTARE, RequestStatus.IN_ELABORAZIONE,
                    RequestStatus.COMPLETATA, RequestStatus.RIFIUTATA, RequestStatus.ANNULLATA),
                    requests.listForBanco().stream().map(r -> r.status()).collect(Collectors.toSet()));
            assertEquals(12, appointments.listForBanco().size());
            assertEquals(Set.of(AppointmentStatus.PENDING_CONFIRMATION, AppointmentStatus.CONFIRMED,
                    AppointmentStatus.PUBLISHED, AppointmentStatus.PERFORMED, AppointmentStatus.CANCELLED),
                    appointments.listForBanco().stream().map(a -> a.status()).collect(Collectors.toSet()));
            assertEquals(10, catalog.listForBanco().size());
            assertEquals(6, territory.listMunicipalities().size());
            assertEquals(8, offers.listForBanco().size());
            assertEquals(9, professionals.listForBanco().size());
            var ids = requests.listForBanco().stream().map(r -> r.id()).collect(Collectors.toSet());
            dataset.run(new DefaultApplicationArguments(new String[0]));
            assertEquals(ids, requests.listForBanco().stream().map(r -> r.id()).collect(Collectors.toSet()));
            as("opt_a"); assertEquals(3, statistics.listMine().size());
            as("opt_b"); assertEquals(3, statistics.listMine().size());
            as("operator_internal"); assertEquals(2, reports.listMine().size());
            as("operator_external"); assertEquals(2, reports.listMine().size());
        } finally { SecurityContextHolder.clearContext(); }
    }
    private void as(String name) {
        var user = users.loadUserByUsername(name);
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(user, null, user.getAuthorities()));
        SecurityContextHolder.setContext(context);
    }
}
