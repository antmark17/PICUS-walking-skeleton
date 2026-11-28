package it.picus.providers.api;

import java.util.Optional;
import java.util.UUID;

/** Port di comando interno: richiede la transazione che sta creando/accettando l'incarico. */
public interface ProviderOfferSelectionLookup {
    Optional<ProviderOfferView> lockEligible(UUID offerId);
}
