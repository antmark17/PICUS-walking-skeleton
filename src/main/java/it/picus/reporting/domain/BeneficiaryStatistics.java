
package it.picus.reporting.domain;

public record BeneficiaryStatistics(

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

    public BeneficiaryStatistics {

        if (totalDistinctBeneficiaries < 0) {
            throw new IllegalArgumentException(
                    "Il totale dei beneficiari non puo' essere negativo"
            );
        }

        validateCount(
                withDisability,
                totalDistinctBeneficiaries,
                "Beneficiari con disabilita'"
        );

        validateCount(
                thirdCountryNationals,
                totalDistinctBeneficiaries,
                "Cittadini di Paesi terzi"
        );

        validateCount(
                foreignersAndMinorities,
                totalDistinctBeneficiaries,
                "Stranieri e minoranze"
        );

        validateCount(
                homeless,
                totalDistinctBeneficiaries,
                "Persone senza dimora"
        );

        validateCount(
                minors,
                totalDistinctBeneficiaries,
                "Minori"
        );

        validateCount(
                adults18To64,
                totalDistinctBeneficiaries,
                "Adulti tra 18 e 64 anni"
        );

        validateCount(
                seniors65Plus,
                totalDistinctBeneficiaries,
                "Persone con almeno 65 anni"
        );

        validateCount(
                familyUnits,
                totalDistinctBeneficiaries,
                "Nuclei familiari"
        );
    }

    private static void validateCount(
            Integer count,
            int total,
            String field
    ) {

        if (count == null) {
            return;
        }

        if (count < 0) {
            throw new IllegalArgumentException(
                    field + ": valore negativo"
            );
        }

        if (count > total) {
            throw new IllegalArgumentException(
                    field + ": valore superiore al totale"
            );
        }
    }

    public static BeneficiaryStatistics empty() {

        return new BeneficiaryStatistics(
                0,
                0,
                0,
                0,
                0,
                null,
                null,
                null,
                null
        );
    }
}
