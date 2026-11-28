package it.picus.matching.application;

import it.picus.matching.api.*;
import java.util.List;
import java.util.UUID;

/** Port: una sola fonte reale per tipo. Le anagrafiche restano nei contratti G1. */
public interface ProviderCandidateSource {
    ProviderKind kind();
    List<ProviderSupply> findForMeasure(UUID measureId);
}
