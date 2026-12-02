package it.picus.requests.api;

import java.util.*;

/** Le aree MVC scelgono esplicitamente il contesto Banco, richiedente o erogatore. */
public interface RequestReadUseCases {
    BancoRequestDetailView getForBanco(UUID requestId);
    OptRequestDetailView getMine(UUID requestId);
    ProviderRequestDetailView getAssigned(UUID requestId);
    List<RequestEventView> timelineForBanco(UUID requestId);
    List<TimelineEventView> timelineMine(UUID requestId);
    List<TimelineEventView> timelineAssigned(UUID requestId);
}
