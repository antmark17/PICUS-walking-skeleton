package it.picus.catalog.domain;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;

class MeasureTest {
    @Test
    void normalizesNamesWithoutChangingIdentityOrVersionOnUpdates() {
        UUID id = UUID.randomUUID();
        Measure original = new Measure(id, "  Sostegno SCOLASTICO  ", " Descrizione ", true, false, 3L);
        assertEquals("sostegno scolastico", original.nameKey());
        assertEquals("Descrizione", original.description());
        Measure changed = original.withDetails("Nuovo nome", "Nuova descrizione", true).withActive(false);
        assertEquals(id, changed.id());
        assertEquals(3L, changed.version());
        assertTrue(changed.remoteAllowed());
        assertFalse(changed.active());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t", "\n"})
    void rejectsMissingNamesAndDescriptions(String invalid) {
        assertThrows(IllegalArgumentException.class, () -> Measure.create(invalid, "Descrizione", false));
        assertThrows(IllegalArgumentException.class, () -> Measure.create("Nome", invalid, false));
    }

    @Test
    void rejectsTextsLongerThanDatabaseFields() {
        assertThrows(IllegalArgumentException.class, () -> Measure.create("a".repeat(121), "Descrizione", false));
        assertThrows(IllegalArgumentException.class, () -> Measure.create("Nome", "a".repeat(2001), false));
    }
}
