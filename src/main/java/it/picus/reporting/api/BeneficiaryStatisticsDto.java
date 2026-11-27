package it.picus.reporting.api;

public record BeneficiaryStatisticsDto(

        int totalDistinctBeneficiaries,
        int withDisability,
        int thirdCountryNationals,
        int foreignersAndMinorities,
        int homeless,
        Integer minors,
        Integer adults18To64,
        Integer seniors65Plus,
        Integer familyUnits

) {
}