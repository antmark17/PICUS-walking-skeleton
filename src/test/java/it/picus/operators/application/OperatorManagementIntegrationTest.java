package it.picus.operators.application;

import it.picus.catalog.api.MeasureCommand;
import it.picus.catalog.application.DemoCatalogSeed;
import it.picus.identity.infrastructure.persistence.OperatorAccountService;
import it.picus.operators.api.OperatorType;
import it.picus.operators.domain.Operator;
import it.picus.operators.domain.OperatorRepository;
import it.picus.organizations.api.DemoOrganizationIds;
import it.picus.territory.application.DemoTerritorySeed;
import it.picus.providers.api.ProfessionalOfferUseCases;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithUserDetails;

import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = "PICUS_DEMO_PASSWORD=password-sintetica-operator-registry")
class OperatorManagementIntegrationTest {
    private static final String PASSWORD = "password-sintetica-operator-registry";
    private static final String NEW_PASSWORD = "nuova-password-operatore-registry";
    @Autowired private OperatorManagementService service;
    @Autowired private OperatorRepository repository;
    @Autowired private OperatorAccountService accounts;
    @Autowired private it.picus.catalog.api.CatalogUseCases catalog;
    @Autowired private ProfessionalOfferUseCases offers;

    @ParameterizedTest
    @EnumSource(value = OperatorType.class, names = {"INTERNO_BANCO", "ESTERNO_BANCO"})
    @WithUserDetails("banco")
    void paidOperatorAndAccountAreRegisteredTogether(OperatorType type) {
        String username = username();
        Operator saved = service.register(data(type, null), username, PASSWORD);
        assertEquals(saved, repository.findById(saved.id()).orElseThrow());
        assertEquals(Set.of(DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT), saved.measureIds());
        assertEquals(DemoTerritorySeed.CENTRE, saved.municipalityCode());
        assertTrue(accounts.findByOperatorId(saved.id()).orElseThrow().enabled());
        assertEquals(username, accounts.findByOperatorId(saved.id()).orElseThrow().username());
        assertTrue(offers.listForBanco().stream().noneMatch(o -> o.operatorId().equals(saved.id())),
                "Le misure dichiarate non creano automaticamente offerte G2");
    }

    @Test @WithUserDetails("banco")
    void optOperatorIsRegisteredWithoutCredentials() {
        Operator saved = service.register(data(OperatorType.ESTERNO_OPT, DemoOrganizationIds.OPT_A), null, null);
        assertEquals(DemoOrganizationIds.OPT_A, saved.organizationId());
        assertFalse(saved.isPersonalAccountEligible());
        assertTrue(accounts.findByOperatorId(saved.id()).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> service.createAccount(saved.id(), username(), PASSWORD));
    }

    @Test @WithUserDetails("banco")
    void rejectsCredentialsForOptAndRequiresCredentialsForPaidOperator() {
        int before = repository.findAll().size();
        assertThrows(IllegalArgumentException.class, () -> service.register(
                data(OperatorType.ESTERNO_OPT, DemoOrganizationIds.OPT_A), username(), PASSWORD));
        assertThrows(IllegalArgumentException.class, () -> service.register(data(OperatorType.INTERNO_BANCO, null), null, null));
        assertEquals(before, repository.findAll().size());
    }

    @Test @WithUserDetails("banco")
    void validatesOptTerritoryMeasuresAndLengths() {
        int before = repository.findAll().size();
        assertThrows(IllegalArgumentException.class, () -> service.register(data(OperatorType.ESTERNO_OPT, UUID.randomUUID()), null, null));
        assertThrows(IllegalArgumentException.class, () -> service.register(new OperatorManagementService.ProfileData(
                "Nome", "Cognome", OperatorType.INTERNO_BANCO, null, null, null, "MISSING", Set.of()), username(), PASSWORD));
        assertThrows(IllegalArgumentException.class, () -> service.register(new OperatorManagementService.ProfileData(
                "Nome", "Cognome", OperatorType.INTERNO_BANCO, null, null, null, null, Set.of(UUID.randomUUID())), username(), PASSWORD));
        assertThrows(IllegalArgumentException.class, () -> service.register(new OperatorManagementService.ProfileData(
                "a".repeat(256), "Cognome", OperatorType.INTERNO_BANCO, null, null, null, null, Set.of()), username(), PASSWORD));
        assertEquals(before, repository.findAll().size());
    }

    @Test @WithUserDetails("banco")
    void duplicateUsernameRollsBackOperatorCreation() {
        String username = username();
        Operator original = service.register(data(OperatorType.INTERNO_BANCO, null), username, PASSWORD);
        var before = repository.findAll();
        assertThrows(IllegalArgumentException.class, () -> service.register(data(OperatorType.ESTERNO_BANCO, null), username, PASSWORD));
        assertEquals(before, repository.findAll());
        assertEquals(original.id(), accounts.findByUsername(username).orElseThrow().operatorId());
    }

    @Test @WithUserDetails("banco")
    void editsProfileAndRejectsStaleVersionIncludingCollectionOnlyChange() {
        Operator saved = service.register(data(OperatorType.INTERNO_BANCO, null), username(), PASSWORD);
        long version = service.detail(saved.id()).version();
        var changed = new OperatorManagementService.ProfileData("Nuovo", "Cognome", OperatorType.ESTERNO_BANCO,
                "nuovo@example.test", "12345", null, DemoTerritorySeed.NEIGHBOR, Set.of(DemoCatalogSeed.SCHOOL_SUPPORT));
        Operator updated = service.update(saved.id(), version, true, changed, null, null);
        assertEquals(saved.id(), updated.id());
        assertEquals("Nuovo", updated.firstName());
        assertEquals("nuovo@example.test", updated.email());
        assertEquals("12345", updated.phone());
        assertEquals(DemoTerritorySeed.NEIGHBOR, updated.municipalityCode());
        assertEquals(Set.of(DemoCatalogSeed.SCHOOL_SUPPORT), updated.measureIds());
        assertTrue(accounts.findByOperatorId(saved.id()).orElseThrow().enabled());
        assertThrows(OptimisticLockingFailureException.class, () -> service.update(saved.id(), version, true,
                data(OperatorType.INTERNO_BANCO, null), null, null));
        long collectionVersion = service.detail(saved.id()).version();
        service.update(saved.id(), collectionVersion, true, new OperatorManagementService.ProfileData(
                updated.firstName(), updated.lastName(), updated.type(), updated.email(), updated.phone(),
                updated.organizationId(), updated.municipalityCode(), Set.of(DemoCatalogSeed.SERVICE_GUIDANCE)), null, null);
        assertTrue(service.detail(saved.id()).version() > collectionVersion);
        assertThrows(OptimisticLockingFailureException.class, () -> service.update(saved.id(), collectionVersion, true, changed, null, null));
        assertEquals(Set.of(DemoCatalogSeed.SERVICE_GUIDANCE), service.detail(saved.id()).operator().measureIds());
    }

    @Test @WithUserDetails("banco")
    void transitionToPaidWithoutAccountIsAtomic() {
        Operator original = service.register(data(OperatorType.ESTERNO_OPT, DemoOrganizationIds.OPT_A), null, null);
        long version = service.detail(original.id()).version();
        var paid = data(OperatorType.ESTERNO_BANCO, null);
        assertThrows(IllegalArgumentException.class, () -> service.update(original.id(), version, true, paid, username(), "short"));
        assertEquals(original, repository.findById(original.id()).orElseThrow());
        assertTrue(accounts.findByOperatorId(original.id()).isEmpty());
        Operator updated = service.update(original.id(), version, true, paid, username(), PASSWORD);
        assertEquals(original.id(), updated.id());
        assertTrue(updated.canLogin());
        assertTrue(accounts.findByOperatorId(original.id()).orElseThrow().enabled());
    }

    @Test @WithUserDetails("banco")
    void lossOfEligibilityRevokesAccountAndRestorationMustBeExplicit() {
        Operator saved = service.register(data(OperatorType.INTERNO_BANCO, null), username(), PASSWORD);
        service.update(saved.id(), service.detail(saved.id()).version(), true,
                data(OperatorType.ESTERNO_OPT, DemoOrganizationIds.OPT_A), null, null);
        assertFalse(accounts.findByOperatorId(saved.id()).orElseThrow().enabled());
        assertThrows(IllegalArgumentException.class, () -> service.restoreAccess(saved.id(), NEW_PASSWORD));
        service.update(saved.id(), service.detail(saved.id()).version(), true, data(OperatorType.ESTERNO_BANCO, null), null, null);
        assertFalse(accounts.findByOperatorId(saved.id()).orElseThrow().enabled());
        assertThrows(IllegalArgumentException.class, () -> service.restoreAccess(saved.id(), PASSWORD));
        service.restoreAccess(saved.id(), NEW_PASSWORD);
        assertTrue(accounts.findByOperatorId(saved.id()).orElseThrow().enabled());
        service.update(saved.id(), service.detail(saved.id()).version(), false, data(OperatorType.ESTERNO_BANCO, null), null, null);
        assertFalse(accounts.findByOperatorId(saved.id()).orElseThrow().enabled());
        assertFalse(repository.findById(saved.id()).orElseThrow().active());
        assertTrue(service.list().stream().anyMatch(op -> op.id().equals(saved.id())));
    }

    @Test @WithUserDetails("opt_a")
    void optCannotManageOperatorRegistry() {
        UUID id = UUID.randomUUID();
        assertThrows(AccessDeniedException.class, service::list);
        assertThrows(AccessDeniedException.class, () -> service.detail(id));
        assertThrows(AccessDeniedException.class, () -> service.register(data(OperatorType.INTERNO_BANCO, null), username(), PASSWORD));
        assertThrows(AccessDeniedException.class, () -> service.update(id, 0, true, data(OperatorType.INTERNO_BANCO, null), null, null));
        assertThrows(AccessDeniedException.class, () -> service.createAccount(id, username(), PASSWORD));
        assertThrows(AccessDeniedException.class, () -> service.restoreAccess(id, NEW_PASSWORD));
    }

    @Test @WithUserDetails("banco")
    void everyActiveProfileNeedsContactsTerritoryAndAtLeastOneMeasure() {
        int before = repository.findAll().size();
        for (var incomplete : java.util.List.of(
                profile(null, "123456", DemoTerritorySeed.CENTRE, Set.of(DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT)),
                profile("senza-chiocciola", "123456", DemoTerritorySeed.CENTRE, Set.of(DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT)),
                profile("test@example.test", " ", DemoTerritorySeed.CENTRE, Set.of(DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT)),
                profile("test@example.test", "123456", null, Set.of(DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT)),
                profile("test@example.test", "123456", DemoTerritorySeed.CENTRE, Set.of()))) {
            assertThrows(ProfileValidationException.class, () -> service.register(incomplete, null, null));
        }
        assertEquals(before, repository.findAll().size());
    }

    @Test @WithUserDetails("banco")
    void legacyIncompleteProfileIsFlaggedAndCanBeDeactivatedWithoutInventingData() {
        Operator legacy = repository.create(new Operator(UUID.randomUUID(), "Profilo", "Storico", OperatorType.ESTERNO_OPT,
                null, null, true, DemoOrganizationIds.OPT_A));
        assertEquals(java.util.List.of("email", "telefono", "territorio", "misure erogabili"), legacy.missingProfileData());
        var same = new OperatorManagementService.ProfileData("Profilo", "Storico", OperatorType.ESTERNO_OPT,
                null, null, DemoOrganizationIds.OPT_A, null, Set.of());
        long version = service.detail(legacy.id()).version();
        assertThrows(ProfileValidationException.class, () -> service.update(legacy.id(), version, true, same, null, null));
        Operator off = service.update(legacy.id(), version, false, same, null, null);
        assertFalse(off.active());
        assertNull(off.email());
    }

    @Test @WithUserDetails("banco")
    void deactivatedMeasuresCannotBeNewlyAssignedButExistingOnesAreKept() {
        Operator saved = service.register(data(OperatorType.ESTERNO_OPT, DemoOrganizationIds.OPT_A), null, null);
        var retired = catalog.createMeasure(new MeasureCommand("Ritirata " + UUID.randomUUID(), "Test", false));
        var assigned = profile("test@example.test", "123456", DemoTerritorySeed.CENTRE, Set.of(retired.id()));
        catalog.setMeasureActive(retired.id(), retired.version(), false);
        assertThrows(ProfileValidationException.class, () -> service.register(assigned, null, null));
        repository.update(new Operator(saved.id(), "Nome", "Cognome", OperatorType.ESTERNO_OPT, "test@example.test", "123456",
                true, DemoOrganizationIds.OPT_A, DemoTerritorySeed.CENTRE, Set.of(retired.id())), service.detail(saved.id()).version());
        var keep = new OperatorManagementService.ProfileData("Nome", "Cognome", OperatorType.ESTERNO_OPT, "test@example.test",
                "123456", DemoOrganizationIds.OPT_A, DemoTerritorySeed.CENTRE, Set.of(retired.id()));
        assertEquals(Set.of(retired.id()),
                service.update(saved.id(), service.detail(saved.id()).version(), true, keep, null, null).measureIds());
    }

    private static OperatorManagementService.ProfileData profile(String email, String phone, String town, Set<UUID> measures) {
        return new OperatorManagementService.ProfileData("Nome", "Cognome", OperatorType.ESTERNO_OPT, email, phone,
                DemoOrganizationIds.OPT_A, town, measures);
    }

    private static OperatorManagementService.ProfileData data(OperatorType type, UUID opt) {
        return new OperatorManagementService.ProfileData("Nome", "Cognome", type, "test@example.test", "123456", opt,
                DemoTerritorySeed.CENTRE, Set.of(DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT));
    }
    private static String username() { return "operator_" + UUID.randomUUID().toString().replace("-", ""); }
}
