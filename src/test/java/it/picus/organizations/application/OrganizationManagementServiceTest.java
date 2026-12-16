package it.picus.organizations.application;

import it.picus.identity.api.ActorRole;
import it.picus.identity.api.AuthenticatedActor;
import it.picus.identity.api.CurrentActorProvider;
import it.picus.organizations.api.OrganizationLookup;
import it.picus.organizations.api.OrganizationSummary;
import it.picus.organizations.domain.Organization;
import it.picus.organizations.domain.OrganizationRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OrganizationManagementServiceTest {

    private static final UUID OPT_A = UUID.randomUUID();
    private static final UUID OPT_B = UUID.randomUUID();

    private OrganizationRepository repository;
    private OrganizationLookup lookup;
    private CurrentActorProvider actorProvider;
    private OrganizationManagementService service;

    @BeforeEach
    void setUp() {

        repository = mock(OrganizationRepository.class);
        lookup = mock(OrganizationLookup.class);
        actorProvider = mock(CurrentActorProvider.class);

        service = new OrganizationManagementService(
                repository,
                lookup,
                actorProvider
        );
    }

    @Test
    void bancoCanCreateOrganization() {

        authenticateBanco();

        when(repository.create(any(Organization.class)))
                .thenAnswer(invocation ->
                        invocation.getArgument(0));

        Organization created = service.create(
                "Nuova OPT",
                profileData()
        );

        assertNotNull(created.id());
        assertEquals("Nuova OPT", created.name());
        assertEquals("Napoli", created.city());
        assertEquals(150, created.assistedCount());

        verify(repository).create(created);
    }

    @Test
    void bancoCanListOrganizations() {

        authenticateBanco();

        List<OrganizationSummary> organizations = List.of(
                new OrganizationSummary(OPT_A, "OPT A"),
                new OrganizationSummary(OPT_B, "OPT B")
        );

        when(lookup.listKnown())
                .thenReturn(organizations);

        assertEquals(
                organizations,
                service.listOrganizations()
        );
    }

    @Test
    void bancoCanReadOrganization() {

        authenticateBanco();

        Organization organization =
                new Organization(OPT_A, "OPT A");

        when(repository.findById(OPT_A))
                .thenReturn(Optional.of(organization));

        assertEquals(
                organization,
                service.findById(OPT_A)
        );
    }

    @Test
    void bancoCanUpdateOrganization() {

        authenticateBanco();

        when(repository.findById(OPT_A))
                .thenReturn(Optional.of(
                        new Organization(OPT_A, "OPT A")
                ));

        when(repository.update(any(Organization.class), eq(0L)))
                .thenAnswer(invocation ->
                        Optional.of(invocation.getArgument(0)));

        Organization updated = service.update(
                OPT_A,
                0L,
                "OPT Aggiornata",
                profileData()
        );

        assertEquals(OPT_A, updated.id());
        assertEquals("OPT Aggiornata", updated.name());
        assertEquals("Napoli", updated.city());

        verify(repository).update(updated, 0L);
    }

    @Test
    void optCanReadOwnOrganization() {

        authenticateOpt(OPT_A);

        Organization organization =
                new Organization(OPT_A, "OPT A");

        when(repository.findById(OPT_A))
                .thenReturn(Optional.of(organization));

        assertEquals(
                organization,
                service.findOwnOrganization()
        );

        verify(repository, never()).findById(OPT_B);
    }

    @Test
    void optCannotReadAnotherOrganization() {

        authenticateOpt(OPT_A);

        assertThrows(
                AccessDeniedException.class,
                () -> service.findById(OPT_B)
        );

        verifyNoInteractions(repository, lookup);
    }

    @Test
    void optCannotPerformAdministrativeOperations() {

        authenticateOpt(OPT_A);

        assertThrows(
                AccessDeniedException.class,
                () -> service.create("Nuova OPT", profileData())
        );

        assertThrows(
                AccessDeniedException.class,
                () -> service.listOrganizations()
        );

        assertThrows(
                AccessDeniedException.class,
                () -> service.update(
                        OPT_B,
                        0L,
                        "OPT Modificata",
                        profileData()
                )
        );

        verifyNoInteractions(repository, lookup);
    }

    @Test
    void optCanCompleteMissingProfileFields() {

        authenticateOpt(OPT_A);

        when(repository.findById(OPT_A))
                .thenReturn(Optional.of(
                        new Organization(OPT_A, "OPT A")
                ));

        when(repository.update(any(Organization.class)))
                .thenAnswer(invocation ->
                        Optional.of(invocation.getArgument(0)));

        Organization completed =
                service.completeOwnProfile(profileData());

        assertEquals(OPT_A, completed.id());
        assertEquals("OPT A", completed.name());
        assertEquals("Via Roma 10", completed.address());
        assertEquals("12345678901", completed.taxCode());
        assertEquals("Napoli", completed.city());
        assertEquals("OPT001", completed.facilityCode());
        assertEquals(150, completed.assistedCount());
        assertEquals(
                "Assistenza alimentare",
                completed.activityType()
        );

        verify(repository).update(completed);
        verify(repository, never()).findById(OPT_B);
    }

    @Test
    void optCannotOverwriteExistingProfileFields() {

        authenticateOpt(OPT_A);

        Organization existing = new Organization(
                OPT_A,
                "OPT Originale",
                "Via Milano 20",
                "98765432101",
                "Salerno",
                "OPT999",
                300,
                "Sostegno sociale"
        );

        when(repository.findById(OPT_A))
                .thenReturn(Optional.of(existing));

        when(repository.update(any(Organization.class)))
                .thenAnswer(invocation ->
                        Optional.of(invocation.getArgument(0)));

        Organization completed =
                service.completeOwnProfile(profileData());

        assertEquals(existing, completed);

        verify(repository).update(existing);
    }

    @Test
    void operatorCannotManageOrganizations() {

        when(actorProvider.currentActor())
                .thenReturn(new AuthenticatedActor(
                        "operator_test",
                        ActorRole.OPERATORE,
                        Optional.empty(),
                        Optional.of(UUID.randomUUID())
                ));

        assertThrows(
                AccessDeniedException.class,
                () -> service.listOrganizations()
        );

        assertThrows(
                AccessDeniedException.class,
                () -> service.findById(OPT_A)
        );

        assertThrows(
                AccessDeniedException.class,
                () -> service.findOwnOrganization()
        );

        assertThrows(
                AccessDeniedException.class,
                () -> service.create("Nuova OPT", profileData())
        );

        assertThrows(
                AccessDeniedException.class,
                () -> service.update(
                        OPT_A,
                        0L,
                        "OPT Modificata",
                        profileData()
                )
        );

        assertThrows(
                AccessDeniedException.class,
                () -> service.completeOwnProfile(profileData())
        );

        verifyNoInteractions(repository, lookup);
    }

    @Test
    void bancoCannotReadUnknownOrganization() {

        authenticateBanco();

        when(repository.findById(OPT_A))
                .thenReturn(Optional.empty());

        assertThrows(
                NoSuchElementException.class,
                () -> service.findById(OPT_A)
        );
    }

    private void authenticateBanco() {

        when(actorProvider.currentActor())
                .thenReturn(new AuthenticatedActor(
                        "banco",
                        ActorRole.BANCO,
                        Optional.empty()
                ));
    }

    private void authenticateOpt(UUID organizationId) {

        when(actorProvider.currentActor())
                .thenReturn(new AuthenticatedActor(
                        "opt_test",
                        ActorRole.OPT,
                        Optional.of(organizationId)
                ));
    }

    private OrganizationManagementService.ProfileData profileData() {

        return new OrganizationManagementService.ProfileData(
                "Via Roma 10",
                "12345678901",
                "Napoli",
                "OPT001",
                150,
                "Assistenza alimentare"
        );
    }
}