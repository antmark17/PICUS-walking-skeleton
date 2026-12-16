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

    // Voci della scheda operatore: tutte facoltative.
    @Column(name = "sheet_birth_place", length = 120) String birthPlace;
    @Column(name = "sheet_birth_date") java.time.LocalDate birthDate;
    @Column(name = "sheet_fiscal_code", length = 16) String fiscalCode;
    @Column(name = "sheet_profession", length = 40) String profession;
    @Column(name = "sheet_contract", length = 40) String contract;
    @Column(name = "sheet_level", length = 4) String level;
    @Column(name = "sheet_hourly_cost", precision = 8, scale = 2) java.math.BigDecimal hourlyCost;
    @Column(name = "sheet_hours_worked", precision = 8, scale = 2) java.math.BigDecimal hoursWorked;
    @Column(name = "sheet_public_households") Integer publicServiceHouseholds;
    @Column(name = "sheet_private_households") Integer privateServiceHouseholds;

    protected BeneficiaryStatisticsEmbeddable() {
    }
}
