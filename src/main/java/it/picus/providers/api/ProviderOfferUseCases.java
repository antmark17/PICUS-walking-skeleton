package it.picus.providers.api;

import java.util.List;
import java.util.UUID;

/** Offerte OPT; gli operatori personali verranno collegati alla directory G1. */
public interface ProviderOfferUseCases {
    ProviderOfferView submitOffer(ProviderOfferCommand command);
    ProviderOfferView updateMine(UUID offerId, long expectedVersion, ProviderOfferCommand command);
    ProviderOfferView suspendMine(UUID offerId, long expectedVersion);
    List<ProviderOfferView> listMine();
    List<ProviderOfferView> listForBanco();
    ProviderOfferView getOffer(UUID offerId);
    List<OfferEventView> getHistory(UUID offerId);
    ProviderOfferView approve(UUID offerId, long expectedVersion);
    ProviderOfferView reject(UUID offerId, long expectedVersion, OfferReviewReason reason);
    ProviderOfferView suspendForBanco(UUID offerId, long expectedVersion);
}
