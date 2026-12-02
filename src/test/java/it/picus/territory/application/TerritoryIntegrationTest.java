package it.picus.territory.application;

import it.picus.identity.api.*;
import it.picus.organizations.domain.DemoOrganizationIds;
import it.picus.territory.api.*;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@SpringBootTest
@Transactional
class TerritoryIntegrationTest {
    @Autowired TerritoryUseCases territories;
    @Autowired TerritoryLookup lookup;
    @Autowired DemoTerritorySeed seed;
    @MockitoBean CurrentActorProvider actors;
    @BeforeEach void banco() {
        when(actors.currentActor()).thenReturn(new AuthenticatedActor("banco", ActorRole.BANCO, Optional.empty()));
    }
    @Test void bordersAreSymmetricAndNeverTransitive() {
        assertTrue(lookup.isLocal(DemoTerritorySeed.CENTRE, DemoTerritorySeed.CENTRE));
        assertTrue(lookup.isLocal(DemoTerritorySeed.CENTRE, DemoTerritorySeed.NEIGHBOR));
        assertTrue(lookup.isLocal(DemoTerritorySeed.NEIGHBOR, DemoTerritorySeed.CENTRE));
        assertFalse(lookup.isLocal(DemoTerritorySeed.CENTRE, DemoTerritorySeed.OUTSIDE));
        territories.setBorder(DemoTerritorySeed.NEIGHBOR, DemoTerritorySeed.CENTRE, false);
        assertFalse(lookup.isLocal(DemoTerritorySeed.CENTRE, DemoTerritorySeed.NEIGHBOR));
        seed.run(null);
        assertFalse(lookup.isLocal(DemoTerritorySeed.CENTRE, DemoTerritorySeed.NEIGHBOR));
    }
    @Test void rejectsSelfBordersUnknownCodesAndUnknownOrganizations() {
        assertThrows(IllegalArgumentException.class, () -> territories.setBorder(DemoTerritorySeed.CENTRE, DemoTerritorySeed.CENTRE, true));
        assertThrows(IllegalArgumentException.class, () -> territories.setBorder(DemoTerritorySeed.CENTRE, "UNKNOWN", true));
        assertThrows(IllegalArgumentException.class, () -> territories.assignOptMunicipality(UUID.randomUUID(), null, DemoTerritorySeed.CENTRE));
    }
    @Test void stableCodesKeepLeadingZerosAndCannotBeReusedForOtherNames() {
        assertEquals("001001", territories.registerMunicipality("001001", "Comune di test").code());
        assertEquals("TEST-CODE", territories.registerMunicipality(" test-code ", "Altro comune demo").code());
        assertThrows(TerritoryConflictException.class, () -> territories.registerMunicipality("001001", "Nome diverso"));
    }
    @Test void onlyBancoAssignsTerritoriesAndStaleUpdatesAreRejected() {
        var initial = territories.getForBanco(DemoOrganizationIds.OPT_A).orElseThrow();
        var updated = territories.assignOptMunicipality(initial.organizationId(), initial.version(), DemoTerritorySeed.OUTSIDE);
        assertTrue(updated.version() > initial.version());
        assertThrows(TerritoryConflictException.class,
                () -> territories.assignOptMunicipality(initial.organizationId(), initial.version(), DemoTerritorySeed.CENTRE));
        assertThrows(TerritoryConflictException.class,
                () -> territories.assignOptMunicipality(initial.organizationId(), null, DemoTerritorySeed.CENTRE));
        seed.run(null);
        assertEquals(DemoTerritorySeed.OUTSIDE, lookup.findOptMunicipalityCode(initial.organizationId()).orElseThrow());
        when(actors.currentActor()).thenReturn(new AuthenticatedActor("opt_a", ActorRole.OPT, Optional.of(DemoOrganizationIds.OPT_A)));
        assertEquals(initial.organizationId(), territories.getMine().orElseThrow().organizationId());
        assertThrows(AccessDeniedException.class, () -> territories.getForBanco(DemoOrganizationIds.OPT_B));
        assertThrows(AccessDeniedException.class, () -> territories.assignOptMunicipality(initial.organizationId(), updated.version(), DemoTerritorySeed.CENTRE));
        assertThrows(AccessDeniedException.class, () -> territories.registerMunicipality("OTHER", "Non autorizzato"));
        assertThrows(AccessDeniedException.class, () -> territories.setBorder(DemoTerritorySeed.CENTRE, DemoTerritorySeed.OUTSIDE, true));
    }
}
