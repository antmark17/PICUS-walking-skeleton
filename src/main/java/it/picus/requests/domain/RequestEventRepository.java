package it.picus.requests.domain;

import java.util.List;
import java.util.UUID;

public interface RequestEventRepository {
    /** Append sotto lock della richiesta, oppure durante la sua creazione nella stessa transazione. */
    void append(RequestEvent event);
    List<RequestEvent> findForRequest(UUID requestId);
}
