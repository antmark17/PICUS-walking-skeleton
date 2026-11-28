package it.picus.providers.application;

import it.picus.catalog.application.DemoCatalogSeed;
import it.picus.identity.api.*;
import it.picus.organizations.domain.DemoOrganizationIds;
import it.picus.providers.api.*;
import it.picus.providers.domain.ProviderOfferRepository;
import it.picus.providers.infrastructure.JpaProviderOfferRepositoryAdapter;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@SpringBootTest
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:offerAtomicity;DB_CLOSE_DELAY=-1")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class ProviderOfferAtomicityTest {
    @Autowired ProviderOfferUseCases offers;
    @Autowired ProviderOfferRepository repository;
    @MockitoBean CurrentActorProvider actors;
    @MockitoSpyBean JpaProviderOfferRepositoryAdapter adapter;

    @Test void auditFailureRollsBackApprovalInAnActualServiceTransaction() {
        when(actors.currentActor()).thenReturn(new AuthenticatedActor("opt", ActorRole.OPT, Optional.of(DemoOrganizationIds.OPT_A)));
        var pending = offers.submitOffer(new ProviderOfferCommand(DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT,
                Set.of(DeliveryMode.REMOTE), null,
                List.of(new WeeklyAvailability(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(12, 0))), List.of()));
        when(actors.currentActor()).thenReturn(new AuthenticatedActor("banco", ActorRole.BANCO, Optional.empty()));
        doThrow(new DataAccessResourceFailureException("Errore audit simulato solo nel test")).when(adapter).appendEvent(any());
        assertThrows(DataAccessResourceFailureException.class, () -> offers.approve(pending.id(), pending.version()));
        var reloaded = repository.findById(pending.id()).orElseThrow();
        assertEquals(ProviderOfferStatus.PENDING_APPROVAL, reloaded.status());
        assertEquals(pending.version(), reloaded.version());
        assertEquals(1, repository.history(pending.id()).size());
    }
}
