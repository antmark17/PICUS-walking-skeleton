package it.picus.providers.infrastructure;

import it.picus.providers.api.*;
import it.picus.providers.domain.ApprovedProviderOffer;
import it.picus.providers.domain.ProviderOffer;
import jakarta.persistence.*;
import java.time.*;
import java.util.*;

@Entity
@Table(name = "provider_offers", uniqueConstraints =
        @UniqueConstraint(name = "uk_opt_measure_offer", columnNames = {"organization_id", "measure_id"}))
public class ProviderOfferEntity {
    @Id private UUID id;
    @Column(name = "organization_id", nullable = false) private UUID organizationId;
    @Column(name = "measure_id", nullable = false) private UUID measureId;
    @ElementCollection
    @CollectionTable(name = "provider_offer_modes", joinColumns = @JoinColumn(name = "offer_id"))
    @Column(name = "delivery_mode", nullable = false, length = 16)
    @Enumerated(EnumType.STRING) private Set<DeliveryMode> modes = new HashSet<>();
    @Column(nullable = false, length = 255) private String venue;
    @ElementCollection
    @CollectionTable(name = "provider_offer_weekly", joinColumns = @JoinColumn(name = "offer_id"))
    @OrderColumn(name = "slot_order") private List<WeeklySlot> availability = new ArrayList<>();
    @ElementCollection
    @CollectionTable(name = "provider_offer_unavailability", joinColumns = @JoinColumn(name = "offer_id"))
    @OrderColumn(name = "period_order") private List<BlackoutPeriod> unavailability = new ArrayList<>();
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 32) private ProviderOfferStatus status;
    @Column(name = "submitted_at", nullable = false) private Instant submittedAt;
    @Column(name = "decided_at") private Instant decidedAt;
    @Column(name = "decided_by", length = 255) private String decidedBy;
    @Enumerated(EnumType.STRING) @Column(length = 32) private OfferReviewReason reason;
    @ElementCollection
    @CollectionTable(name = "provider_offer_approved_modes", joinColumns = @JoinColumn(name = "offer_id"))
    @Column(name = "delivery_mode", nullable = false, length = 16)
    @Enumerated(EnumType.STRING) private Set<DeliveryMode> approvedModes = new HashSet<>();
    @Column(name = "approved_venue", length = 255) private String approvedVenue;
    @ElementCollection
    @CollectionTable(name = "provider_offer_approved_weekly", joinColumns = @JoinColumn(name = "offer_id"))
    @OrderColumn(name = "slot_order") private List<WeeklySlot> approvedAvailability = new ArrayList<>();
    @ElementCollection
    @CollectionTable(name = "provider_offer_approved_unavailability", joinColumns = @JoinColumn(name = "offer_id"))
    @OrderColumn(name = "period_order") private List<BlackoutPeriod> approvedUnavailability = new ArrayList<>();
    @Column(name = "approved_submitted_at") private Instant approvedSubmittedAt;
    @Column(name = "approved_decided_at") private Instant approvedDecidedAt;
    @Column(name = "approved_decided_by", length = 255) private String approvedDecidedBy;
    @Column(name = "approved_content_version") private Long approvedContentVersion;
    @Version private Long version;
    protected ProviderOfferEntity() {}

    static ProviderOfferEntity from(ProviderOffer offer) {
        var entity = new ProviderOfferEntity();
        entity.id = offer.id(); entity.organizationId = offer.organizationId(); entity.measureId = offer.measureId();
        entity.modes = new HashSet<>(offer.modes()); entity.venue = offer.venue();
        entity.availability = new ArrayList<>(offer.availability().stream().map(WeeklySlot::new).toList());
        entity.unavailability = new ArrayList<>(offer.unavailability().stream().map(BlackoutPeriod::new).toList());
        entity.status = offer.status(); entity.submittedAt = offer.submittedAt(); entity.decidedAt = offer.decidedAt();
        entity.decidedBy = offer.decidedBy(); entity.reason = offer.reason(); entity.version = offer.version();
        if (offer.approvedVersion() != null) {
            var approved = offer.approvedVersion();
            entity.approvedModes = new HashSet<>(approved.modes()); entity.approvedVenue = approved.venue();
            entity.approvedAvailability = new ArrayList<>(approved.availability().stream().map(WeeklySlot::new).toList());
            entity.approvedUnavailability = new ArrayList<>(approved.unavailability().stream().map(BlackoutPeriod::new).toList());
            entity.approvedSubmittedAt = approved.submittedAt(); entity.approvedDecidedAt = approved.decidedAt();
            entity.approvedDecidedBy = approved.decidedBy();
        }
        entity.approvedContentVersion = offer.approvedContentVersion();
        return entity;
    }
    ProviderOffer toDomain() {
        ApprovedProviderOffer approved = approvedSubmittedAt == null ? null : new ApprovedProviderOffer(
                approvedModes, approvedVenue, approvedAvailability.stream().map(WeeklySlot::toValue).toList(),
                approvedUnavailability.stream().map(BlackoutPeriod::toValue).toList(), approvedSubmittedAt,
                approvedDecidedAt, approvedDecidedBy);
        return new ProviderOffer(id, organizationId, measureId, modes, venue,
                availability.stream().map(WeeklySlot::toValue).toList(),
                unavailability.stream().map(BlackoutPeriod::toValue).toList(), status,
                submittedAt, decidedAt, decidedBy, reason, version, approvedContentVersion, approved);
    }

    @Embeddable
    public static class WeeklySlot {
        @Enumerated(EnumType.STRING) @Column(name = "weekday", nullable = false, length = 16) private DayOfWeek day;
        @Column(name = "slot_start", nullable = false) private LocalTime start;
        @Column(name = "slot_end", nullable = false) private LocalTime end;
        protected WeeklySlot() {}
        public WeeklySlot(WeeklyAvailability slot) { day = slot.day(); start = slot.start(); end = slot.end(); }
        public WeeklyAvailability toValue() { return new WeeklyAvailability(day, start, end); }
    }

    @Embeddable
    public static class BlackoutPeriod {
        @Column(name = "unavailable_from", nullable = false) private LocalDateTime from;
        @Column(name = "unavailable_to", nullable = false) private LocalDateTime to;
        protected BlackoutPeriod() {}
        public BlackoutPeriod(UnavailabilityPeriod period) { from = period.from(); to = period.to(); }
        public UnavailabilityPeriod toValue() { return new UnavailabilityPeriod(from, to); }
    }
}
