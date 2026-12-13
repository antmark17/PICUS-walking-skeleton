package it.picus.reporting.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public class BeneficiaryStatisticsEmbeddable {

    @Column(name = "total_distinct_beneficiaries", nullable = false)
    int totalDistinctBeneficiaries;

    @Column(name = "with_disability", nullable = false)
    int withDisability;

    @Column(name = "third_country_nationals", nullable = false)
    int thirdCountryNationals;

    @Column(name = "foreigners_and_minorities", nullable = false)
    int foreignersAndMinorities;

    @Column(name = "homeless", nullable = false)
    int homeless;

    @Column(name = "minors")
    Integer minors;

    @Column(name = "adults_18_to_64")
    Integer adults18To64;

    @Column(name = "seniors_65_plus")
    Integer seniors65Plus;

    @Column(name = "family_units")
    Integer familyUnits;

    @Column(name = "women")
    Integer women;

    @Column(name = "men")
    Integer men;

    @Column(name = "adults_18_to_29")
    Integer adults18To29;

    @Column(name = "adults_30_to_64")
    Integer adults30To64;

    @Column(name = "seniors_over_65")
    Integer seniorsOver65;

    protected BeneficiaryStatisticsEmbeddable() {
    }
}
