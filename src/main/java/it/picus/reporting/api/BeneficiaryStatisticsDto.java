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
        Integer familyUnits,

        Integer women,

        Integer men,

        Integer adults18To29,

        Integer adults30To64,

        Integer seniorsOver65

) {

    /** Compatibilita con il tracciato V34: i dettagli nuovi restano non dichiarati. */
    public BeneficiaryStatisticsDto(
            int totalDistinctBeneficiaries, int withDisability, int thirdCountryNationals,
            int foreignersAndMinorities, int homeless, Integer minors,
            Integer adults18To64, Integer seniors65Plus, Integer familyUnits
    ) {
        this(totalDistinctBeneficiaries, withDisability, thirdCountryNationals,
                foreignersAndMinorities, homeless, minors, adults18To64,
                seniors65Plus, familyUnits, null, null, null, null, null);
    }
}