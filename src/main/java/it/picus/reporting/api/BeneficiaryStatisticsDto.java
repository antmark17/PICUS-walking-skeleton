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

        Integer seniorsOver65,

        it.picus.reporting.api.OperatorSheet sheet

) {

    public BeneficiaryStatisticsDto(
            int totalDistinctBeneficiaries, int withDisability, int thirdCountryNationals,
            int foreignersAndMinorities, int homeless, Integer minors, Integer adults18To64,
            Integer seniors65Plus, Integer familyUnits, Integer women, Integer men,
            Integer adults18To29, Integer adults30To64, Integer seniorsOver65
    ) {
        this(totalDistinctBeneficiaries, withDisability, thirdCountryNationals, foreignersAndMinorities,
                homeless, minors, adults18To64, seniors65Plus, familyUnits, women, men, adults18To29,
                adults30To64, seniorsOver65, null);
    }

    /** Compatibilita con il tracciato V34: i dettagli nuovi restano non dichiarati. */
    public BeneficiaryStatisticsDto(
            int totalDistinctBeneficiaries, int withDisability, int thirdCountryNationals,
            int foreignersAndMinorities, int homeless, Integer minors,
            Integer adults18To64, Integer seniors65Plus, Integer familyUnits
    ) {
        this(totalDistinctBeneficiaries, withDisability, thirdCountryNationals,
                foreignersAndMinorities, homeless, minors, adults18To64,
                seniors65Plus, familyUnits, null, null, null, null, null, null);
    }
}