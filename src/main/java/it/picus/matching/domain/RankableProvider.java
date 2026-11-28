package it.picus.matching.domain;

import it.picus.matching.api.ProviderSupply;
import java.util.Objects;
import java.util.OptionalLong;

public record RankableProvider(ProviderSupply supply, OptionalLong activeAppointmentLoad) {
    public RankableProvider {
        Objects.requireNonNull(supply, "supply"); Objects.requireNonNull(activeAppointmentLoad, "activeAppointmentLoad");
        if (activeAppointmentLoad.isPresent() && activeAppointmentLoad.getAsLong() < 0) throw new IllegalArgumentException("Carico negativo");
    }
}
