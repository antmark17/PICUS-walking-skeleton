package it.picus.identity.api;

import java.util.UUID;

/**
 * Sola lettura: un erogatore puo ricevere e rispondere a una proposta solo con un account abilitato.
 * Non espone credenziali.
 */
public interface ProviderAccountLookup {
    boolean organizationHasActiveAccount(UUID organizationId);

    boolean operatorHasActiveAccount(UUID operatorId);
}
