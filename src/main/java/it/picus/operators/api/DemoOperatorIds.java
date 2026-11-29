
package it.picus.operators.api;

import java.util.UUID;

/**
 * Identificativi stabili degli operatori dimostrativi.
 */
public final class DemoOperatorIds {

    public static final UUID INTERNAL =
            UUID.fromString(
                    "99000000-0000-4000-8000-000000000001"
            );

    public static final UUID EXTERNAL =
            UUID.fromString(
                    "99000000-0000-4000-8000-000000000002"
            );

    public static final UUID EXTERNAL_OPT =
            UUID.fromString(
                    "99000000-0000-4000-8000-000000000003"
            );

    private DemoOperatorIds() {
        throw new AssertionError("Classe di sole costanti");
    }
}
