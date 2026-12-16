package it.picus.integration;

import it.picus.catalog.application.DemoCatalogSeed;
import it.picus.providers.api.DeliveryMode;
import it.picus.providers.api.ProviderOfferCommand;
import it.picus.providers.api.WeeklyAvailability;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

final class TestOffers {
    static ProviderOfferCommand schoolSupport() {
        return new ProviderOfferCommand(DemoCatalogSeed.SCHOOL_SUPPORT, Set.of(DeliveryMode.IN_PERSON), "Sede sintetica",
                List.of(new WeeklyAvailability(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(12, 0))), List.of());
    }
}
