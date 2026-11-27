
package it.picus.organizations.domain;

import java.util.UUID;

/**
 * Classe mantenuta per compatibilita con la baseline.
 */
public final class DemoOrganizationIds {

    public static final UUID OPT_A =
            it.picus.organizations.api.DemoOrganizationIds.OPT_A;

    public static final UUID OPT_B =
            it.picus.organizations.api.DemoOrganizationIds.OPT_B;

    private DemoOrganizationIds() {
        throw new AssertionError("Classe di sole costanti");
    }
}
