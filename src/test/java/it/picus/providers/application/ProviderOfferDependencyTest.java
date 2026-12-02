package it.picus.providers.application;

import it.picus.catalog.api.*;
import it.picus.identity.api.*;
import it.picus.organizations.api.OrganizationLookup;
import it.picus.providers.api.*;
import it.picus.providers.domain.ProviderOfferRepository;
import it.picus.territory.api.TerritoryLookup;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProviderOfferDependencyTest {
    @Test void missingTerritoryIntegrationCannotProduceAnEligibleOrSavedOffer() {
        var repository = mock(ProviderOfferRepository.class);
        var organizations = mock(OrganizationLookup.class);
        var measures = mock(MeasureLookup.class);
        var territories = mock(TerritoryLookup.class);
        UUID organizationId = UUID.randomUUID(); UUID measureId = UUID.randomUUID();
        when(organizations.existsById(organizationId)).thenReturn(true);
        when(measures.findById(measureId)).thenReturn(Optional.of(new MeasureView(measureId, "Misura", "Test", true, true, 0)));
        var service = new ProviderOfferService(repository,
                () -> new AuthenticatedActor("opt", ActorRole.OPT, Optional.of(organizationId)), organizations,
                measures, territories, Clock.systemUTC());
        assertThrows(IllegalArgumentException.class, () -> service.submitOffer(new ProviderOfferCommand(
                measureId, Set.of(DeliveryMode.REMOTE), null,
                List.of(new WeeklyAvailability(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(12, 0))), List.of())));
        verifyNoInteractions(repository);
    }
}
