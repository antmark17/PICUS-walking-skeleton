
package it.picus.organizations.infrastructure;

import it.picus.organizations.api.DemoOrganizationIds;
import it.picus.organizations.api.OrganizationLookup;
import it.picus.organizations.api.OrganizationSummary;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class OrganizationLookupContractTest {

    private final OrganizationLookup lookup =
            new InMemoryOrganizationLookup();

    @Test
    void retrievesOptA() {

        OrganizationSummary organization = lookup
                .lookup(DemoOrganizationIds.OPT_A)
                .orElseThrow();

        assertEquals(
                DemoOrganizationIds.OPT_A,
                organization.id()
        );

        assertEquals("OPT A", organization.name());

        assertTrue(
                lookup.existsById(organization.id())
        );
    }

    @Test
    void retrievesOptB() {

        OrganizationSummary organization = lookup
                .lookup(DemoOrganizationIds.OPT_B)
                .orElseThrow();

        assertEquals(
                DemoOrganizationIds.OPT_B,
                organization.id()
        );

        assertEquals("OPT B", organization.name());

        assertTrue(
                lookup.existsById(organization.id())
        );
    }

    @Test
    void returnsEmptyForUnknownOrganization() {

        UUID unknownId = UUID.randomUUID();

        assertFalse(
                lookup.existsById(unknownId)
        );

        assertTrue(
                lookup.lookup(unknownId).isEmpty()
        );
    }

    @Test
    void handlesNullOrganizationId() {

        assertFalse(lookup.existsById(null));

        assertTrue(lookup.lookup(null).isEmpty());
    }

    @Test
    void preservesCompatibilityWithLegacyImplementations() {

        OrganizationLookup legacyLookup =
                id -> DemoOrganizationIds.OPT_A.equals(id);

        assertTrue(
                legacyLookup.existsById(
                        DemoOrganizationIds.OPT_A
                )
        );

        assertTrue(
                legacyLookup.lookup(
                        DemoOrganizationIds.OPT_A
                ).isEmpty()
        );
    }

    @Test
    void rejectsInvalidOrganizationSummary() {

        assertThrows(
                NullPointerException.class,
                () -> new OrganizationSummary(null, "OPT")
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> new OrganizationSummary(
                        UUID.randomUUID(),
                        " "
                )
        );
    }
}
