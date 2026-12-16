package it.picus.requests.application;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import it.picus.identity.api.ActorRole;
import it.picus.catalog.api.MeasureLookup;
import it.picus.catalog.api.MeasureView;
import it.picus.identity.api.AuthenticatedActor;
import it.picus.identity.api.CurrentActorProvider;
import it.picus.requests.domain.RequestStatus;
import it.picus.requests.domain.ServiceRequest;
import it.picus.requests.domain.RequestEventRepository;
import it.picus.requests.infrastructure.JpaServiceRequestRepositoryAdapter;
import it.picus.requests.infrastructure.ServiceRequestMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DataJpaTest
@Import({JpaServiceRequestRepositoryAdapter.class, ServiceRequestMapper.class})
class RequestOwnershipIntegrationTest {
    @Autowired JpaServiceRequestRepositoryAdapter repository;

    @Test
    void optCannotReadOrModifyThirtyRequestsOwnedByAnotherOrganization() {
        UUID organizationA = UUID.randomUUID();
        UUID organizationB = UUID.randomUUID();
        List<UUID> organizationARequestIds = new ArrayList<>();
        for (int index = 0; index < 30; index++) {
            ServiceRequest request = ServiceRequest.create(
                    organizationA,
                    "Misura campione " + index);
            repository.save(request);
            organizationARequestIds.add(request.getId());
        }

        CurrentActorProvider actorProvider = () -> new AuthenticatedActor(
                "opt-b@example.test",
                ActorRole.OPT,
                Optional.of(organizationB));
        RequestService service = new RequestService(
                repository,
                actorProvider,
                organizationId -> true,
                mock(MeasureLookup.class), mock(RequestEventRepository.class));

        for (UUID requestId : organizationARequestIds) {
            assertThrows(RequestNotFoundException.class, () -> service.getMine(requestId));
        }

        assertTrue(service.listMine().isEmpty());
        List<ServiceRequest> persisted = repository.findAll();
        assertEquals(30, persisted.size());
        assertTrue(persisted.stream().allMatch(request ->
                request.getOrganizationId().equals(organizationA)
                        && request.getStatus() == RequestStatus.DA_VALUTARE));
    }

    @Test
    void retryingTheSameSubmissionThirtyTimesRecordsOneRequest() {
        UUID organization = UUID.randomUUID();
        var measures = mock(MeasureLookup.class);
        when(measures.findByName("Tutela legale")).thenReturn(Optional.of(
                new MeasureView(UUID.randomUUID(), "Tutela legale", "", true, false, 0)));
        RequestService service = new RequestService(repository,
                () -> new AuthenticatedActor("opt@example.test", ActorRole.OPT, Optional.of(organization)),
                organizationId -> true, measures, mock(RequestEventRepository.class));
        UUID submission = UUID.randomUUID();

        for (int retry = 0; retry < 30; retry++) {
            assertEquals(submission, service.submitRequest("Tutela legale", submission));
        }

        assertEquals(1, repository.findAll().size());
    }
}
