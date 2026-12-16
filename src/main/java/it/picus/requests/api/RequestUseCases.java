package it.picus.requests.api;

import java.util.List;
import java.util.UUID;

/** Contratto concordato tra Requests (G2) e web MVC (G3). */
public interface RequestUseCases {
    UUID submitRequest(String misuraRichiesta);

    /** Same form sent twice (retry, double click) yields the request already recorded, never a copy. */
    default UUID submitRequest(String misuraRichiesta, UUID submissionId) {
        return submitRequest(misuraRichiesta);
    }
    /** Invio per identificativo stabile; anche la misura deve risultare attiva. */
    UUID submitRequestForMeasure(UUID measureId);
    List<RequestView> listMine();
    RequestView getMine(UUID id);
    List<RequestView> listForBanco();
    RequestView getForBanco(UUID id);
    void startProcessing(UUID id);
}
