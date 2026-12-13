
package it.picus.reporting.infrastructure.persistence;

import it.picus.reporting.domain.BeneficiaryStatistics;
import it.picus.reporting.domain.OptMeasureStatistics;
import it.picus.reporting.domain.ReportingPeriod;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "opt_measure_statistics",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_opt_measure_period",
                        columnNames = {
                                "organization_id",
                                "measure_id",
                                "report_year",
                                "report_quarter"
                        }
                )
        }
)
public class OptMeasureStatisticsEntity {

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(
            name = "organization_id",
            nullable = false,
            updatable = false
    )
    private UUID organizationId;

    @Column(
            name = "measure_id",
            nullable = false,
            updatable = false
    )
    private UUID measureId;

    @Column(
            name = "report_year",
            nullable = false,
            updatable = false
    )
    private int reportYear;

    @Column(
            name = "report_quarter",
            nullable = false,
            updatable = false
    )
    private int reportQuarter;

    @Column(
            name = "total_distinct_beneficiaries",
            nullable = false
    )
    private int totalDistinctBeneficiaries;

    @Column(name = "with_disability", nullable = false)
    private int withDisability;

    @Column(name = "third_country_nationals", nullable = false)
    private int thirdCountryNationals;

    @Column(name = "foreigners_and_minorities", nullable = false)
    private int foreignersAndMinorities;

    @Column(nullable = false)
    private int homeless;

    private Integer minors;

    @Column(name = "adults_18_to_64")
    private Integer adults18To64;

    @Column(name = "seniors_65_plus")
    private Integer seniors65Plus;

    @Column(name = "family_units")
    private Integer familyUnits;

    @Column(name = "women")
    private Integer women;

    @Column(name = "men")
    private Integer men;

    @Column(name = "adults_18_to_29")
    private Integer adults18To29;

    @Column(name = "adults_30_to_64")
    private Integer adults30To64;

    @Column(name = "seniors_over_65")
    private Integer seniorsOver65;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(nullable = false)
    private Long version;

    protected OptMeasureStatisticsEntity() {
    }

    // =============================================
    // CREAZIONE ENTITY DAL MODELLO DI DOMINIO
    // =============================================

    static OptMeasureStatisticsEntity fromDomain(
            OptMeasureStatistics statistics
    ) {

        OptMeasureStatisticsEntity entity =
                new OptMeasureStatisticsEntity();

        entity.id = statistics.id();

        entity.organizationId =
                statistics.organizationId();

        entity.measureId =
                statistics.measureId();

        entity.reportYear =
                statistics.period().year();

        entity.reportQuarter =
                statistics.period().quarter();

        entity.updateCounts(statistics);

        return entity;
    }

    // =============================================
    // AGGIORNAMENTO DEI CAMPI MODIFICABILI
    // =============================================

    void updateCounts(
            OptMeasureStatistics statistics
    ) {

        BeneficiaryStatistics counts =
                statistics.statistics();

        this.totalDistinctBeneficiaries =
                counts.totalDistinctBeneficiaries();

        this.withDisability =
                counts.withDisability();

        this.thirdCountryNationals =
                counts.thirdCountryNationals();

        this.foreignersAndMinorities =
                counts.foreignersAndMinorities();

        this.homeless =
                counts.homeless();

        this.minors =
                counts.minors();

        this.adults18To64 =
                counts.adults18To64();

        this.seniors65Plus =
                counts.seniors65Plus();

        this.familyUnits =
                counts.familyUnits();
        this.women = counts.women();
        this.men = counts.men();
        this.adults18To29 = counts.adults18To29();
        this.adults30To64 = counts.adults30To64();
        this.seniorsOver65 = counts.seniorsOver65();

        this.updatedAt =
                statistics.updatedAt();
    }

    // =============================================
    // CONVERSIONE VERSO IL DOMINIO
    // =============================================

    OptMeasureStatistics toDomain() {

        BeneficiaryStatistics counts =
                new BeneficiaryStatistics(
                        totalDistinctBeneficiaries,
                        withDisability,
                        thirdCountryNationals,
                        foreignersAndMinorities,
                        homeless,
                        minors,
                        adults18To64,
                        seniors65Plus,
                        familyUnits,
                        women,
                        men,
                        adults18To29,
                        adults30To64,
                        seniorsOver65
                );

        return new OptMeasureStatistics(
                id,
                organizationId,
                measureId,
                new ReportingPeriod(
                        reportYear,
                        reportQuarter
                ),
                counts,
                updatedAt
        );
    }

    Long getVersion() {
        return version;
    }
}
