package it.picus.providers.api;

import java.util.List;
import java.util.UUID;

public interface ProfessionalOfferUseCases {
    ProfessionalOfferView submitMine(ProfessionalOfferCommand command);
    ProfessionalOfferView registerRemoteForBanco(UUID operatorId, ProfessionalOfferCommand command);
    ProfessionalOfferView updateMine(UUID offerId, long expectedVersion, ProfessionalOfferCommand command);
    ProfessionalOfferView updateForBanco(UUID offerId, long expectedVersion, ProfessionalOfferCommand command);
    ProfessionalOfferView suspendMine(UUID offerId, long expectedVersion);
    List<ProfessionalOfferView> listMine();
    List<ProfessionalOfferView> listForBanco();
    ProfessionalOfferView approve(UUID offerId, long expectedVersion);
    ProfessionalOfferView reject(UUID offerId, long expectedVersion, OfferReviewReason reason);
    ProfessionalOfferView suspendForBanco(UUID offerId, long expectedVersion);
    List<OfferEventView> getHistory(UUID offerId);
}
