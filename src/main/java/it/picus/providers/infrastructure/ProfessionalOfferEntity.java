package it.picus.providers.infrastructure;

import it.picus.matching.api.ProviderKind;
import it.picus.providers.api.*;
import it.picus.providers.domain.ProfessionalOffer;
import jakarta.persistence.*;
import java.time.*;
import java.util.*;

@Entity
@Table(name = "professional_offers", uniqueConstraints = @UniqueConstraint(
        name = "uk_professional_measure_offer", columnNames = {"provider_kind", "operator_id", "measure_id"}))
public class ProfessionalOfferEntity {
    @Id private UUID id;
    @Enumerated(EnumType.STRING) @Column(name = "provider_kind", nullable = false, length = 32) private ProviderKind kind;
    @Column(name = "operator_id", nullable = false) private UUID operatorId;
    @Column(name = "measure_id", nullable = false) private UUID measureId;
    @Column(name = "municipality_code", length = 32) private String municipalityCode;
    @ElementCollection @CollectionTable(name = "professional_offer_modes", joinColumns = @JoinColumn(name = "offer_id"))
    @Column(name = "delivery_mode", nullable = false, length = 16)
    @Enumerated(EnumType.STRING) private Set<DeliveryMode> modes = new HashSet<>();
    @Column(nullable = false, length = 255) private String venue;
    @ElementCollection @CollectionTable(name = "professional_offer_weekly", joinColumns = @JoinColumn(name = "offer_id"))
    @OrderColumn(name = "slot_order") private List<ProviderOfferEntity.WeeklySlot> availability = new ArrayList<>();
    @ElementCollection @CollectionTable(name = "professional_offer_unavailability", joinColumns = @JoinColumn(name = "offer_id"))
    @OrderColumn(name = "period_order") private List<ProviderOfferEntity.BlackoutPeriod> unavailability = new ArrayList<>();
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 32) private ProviderOfferStatus status;
    @Column(name = "submitted_at", nullable = false) private Instant submittedAt;
    @Column(name = "decided_at") private Instant decidedAt;
    @Column(name = "decided_by", length = 255) private String decidedBy;
    @Enumerated(EnumType.STRING) @Column(length = 32) private OfferReviewReason reason;
    @Version private Long version;
    protected ProfessionalOfferEntity() {}

    static ProfessionalOfferEntity from(ProfessionalOffer offer) {
        var entity = new ProfessionalOfferEntity();
        entity.id = offer.id(); entity.kind = offer.kind(); entity.operatorId = offer.operatorId();
        entity.measureId = offer.measureId(); entity.municipalityCode = offer.municipalityCode();
        entity.modes = new HashSet<>(offer.modes()); entity.venue = offer.venue();
        entity.availability = new ArrayList<>(offer.availability().stream().map(ProviderOfferEntity.WeeklySlot::new).toList());
        entity.unavailability = new ArrayList<>(offer.unavailability().stream().map(ProviderOfferEntity.BlackoutPeriod::new).toList());
        entity.status = offer.status(); entity.submittedAt = offer.submittedAt(); entity.decidedAt = offer.decidedAt();
        entity.decidedBy = offer.decidedBy(); entity.reason = offer.reason(); entity.version = offer.version();
        return entity;
    }

    ProfessionalOffer toDomain() {
        return new ProfessionalOffer(id, kind, operatorId, measureId, municipalityCode, modes, venue,
                availability.stream().map(ProviderOfferEntity.WeeklySlot::toValue).toList(),
                unavailability.stream().map(ProviderOfferEntity.BlackoutPeriod::toValue).toList(),
                status, submittedAt, decidedAt, decidedBy, reason, version);
    }
}
