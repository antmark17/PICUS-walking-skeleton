package it.picus.providers.infrastructure;

import it.picus.matching.api.ProviderKind;
import it.picus.providers.api.*;
import it.picus.providers.domain.ApprovedProfessionalOffer;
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
    @Column(name = "approved_municipality_code", length = 32) private String approvedMunicipalityCode;
    @ElementCollection @CollectionTable(name = "professional_offer_approved_modes", joinColumns = @JoinColumn(name = "offer_id"))
    @Column(name = "delivery_mode", nullable = false, length = 16)
    @Enumerated(EnumType.STRING) private Set<DeliveryMode> approvedModes = new HashSet<>();
    @Column(name = "approved_venue", length = 255) private String approvedVenue;
    @ElementCollection @CollectionTable(name = "professional_offer_approved_weekly", joinColumns = @JoinColumn(name = "offer_id"))
    @OrderColumn(name = "slot_order") private List<ProviderOfferEntity.WeeklySlot> approvedAvailability = new ArrayList<>();
    @ElementCollection @CollectionTable(name = "professional_offer_approved_unavailability", joinColumns = @JoinColumn(name = "offer_id"))
    @OrderColumn(name = "period_order") private List<ProviderOfferEntity.BlackoutPeriod> approvedUnavailability = new ArrayList<>();
    @Column(name = "approved_submitted_at") private Instant approvedSubmittedAt;
    @Column(name = "approved_decided_at") private Instant approvedDecidedAt;
    @Column(name = "approved_decided_by", length = 255) private String approvedDecidedBy;
    @Column(name = "approved_content_version") private Long approvedContentVersion;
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
        if (offer.approvedVersion() != null) {
            var approved = offer.approvedVersion(); entity.approvedMunicipalityCode = approved.municipalityCode();
            entity.approvedModes = new HashSet<>(approved.modes()); entity.approvedVenue = approved.venue();
            entity.approvedAvailability = new ArrayList<>(approved.availability().stream().map(ProviderOfferEntity.WeeklySlot::new).toList());
            entity.approvedUnavailability = new ArrayList<>(approved.unavailability().stream().map(ProviderOfferEntity.BlackoutPeriod::new).toList());
            entity.approvedSubmittedAt = approved.submittedAt(); entity.approvedDecidedAt = approved.decidedAt();
            entity.approvedDecidedBy = approved.decidedBy();
        }
        entity.approvedContentVersion = offer.approvedContentVersion();
        return entity;
    }

    ProfessionalOffer toDomain() {
        ApprovedProfessionalOffer approved = approvedSubmittedAt == null ? null : new ApprovedProfessionalOffer(
                approvedMunicipalityCode, approvedModes, approvedVenue,
                approvedAvailability.stream().map(ProviderOfferEntity.WeeklySlot::toValue).toList(),
                approvedUnavailability.stream().map(ProviderOfferEntity.BlackoutPeriod::toValue).toList(),
                approvedSubmittedAt, approvedDecidedAt, approvedDecidedBy);
        return new ProfessionalOffer(id, kind, operatorId, measureId, municipalityCode, modes, venue,
                availability.stream().map(ProviderOfferEntity.WeeklySlot::toValue).toList(),
                unavailability.stream().map(ProviderOfferEntity.BlackoutPeriod::toValue).toList(),
                status, submittedAt, decidedAt, decidedBy, reason, version, approvedContentVersion, approved);
    }
}
