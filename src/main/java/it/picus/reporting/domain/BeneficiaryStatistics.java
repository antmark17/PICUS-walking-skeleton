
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

        Integer familyUnits,

        Integer women,

        Integer men,

        Integer adults18To29,

        Integer adults30To64,

        Integer seniorsOver65,

        it.picus.reporting.api.OperatorSheet sheet

) {

    public BeneficiaryStatistics(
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
    public BeneficiaryStatistics(
            int totalDistinctBeneficiaries, int withDisability, int thirdCountryNationals,
            int foreignersAndMinorities, int homeless, Integer minors,
            Integer adults18To64, Integer seniors65Plus, Integer familyUnits
    ) {
        this(totalDistinctBeneficiaries, withDisability, thirdCountryNationals,
                foreignersAndMinorities, homeless, minors, adults18To64,
                seniors65Plus, familyUnits, null, null, null, null, null, null);
    }

    public BeneficiaryStatistics {
        if (sheet != null && familyUnits != null) {
            if (sheet.publicServiceHouseholds() != null && sheet.publicServiceHouseholds() > familyUnits
                    || sheet.privateServiceHouseholds() != null && sheet.privateServiceHouseholds() > familyUnits) {
                throw new IllegalArgumentException("I nuclei accompagnati non possono superare i nuclei incontrati");
            }
        }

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

        validateCount(women, totalDistinctBeneficiaries, "Donne");
        validateCount(men, totalDistinctBeneficiaries, "Uomini");
        validateCount(adults18To29, totalDistinctBeneficiaries, "Eta 18-29");
        validateCount(adults30To64, totalDistinctBeneficiaries, "Eta 30-64");
        validateCount(seniorsOver65, totalDistinctBeneficiaries, "Eta 65 anni e oltre");

        // Le righe V34 non hanno necessariamente questi dettagli.
        // Se si dichiara il genere, entrambi i conteggi devono quadrare.
        if (women != null || men != null) {
            if (women == null || men == null
                    || (long) women + men != totalDistinctBeneficiaries) {
                throw new IllegalArgumentException(
                        "Donne e uomini devono essere entrambi dichiarati e sommare al totale");
            }
        }

        // Convenzione provvisoria: l'ultima fascia e "65 anni e oltre" (il modello scrive >65 e
        // lascia i 65 anni non assegnati). Il dato storico V34 non viene riscritto e, finche il
        // committente non conferma, la somma delle fasce puo restare inferiore al totale.
        if (adults18To29 != null || adults30To64 != null || seniorsOver65 != null) {
            if (minors == null || adults18To29 == null
                    || adults30To64 == null || seniorsOver65 == null) {
                throw new IllegalArgumentException("Compilare tutte le fasce di eta dichiarate");
            }
            long ageTotal = (long) minors + adults18To29 + adults30To64 + seniorsOver65;
            if (ageTotal > totalDistinctBeneficiaries) {
                throw new IllegalArgumentException("La somma delle fasce di eta supera il totale");
            }
        }
        // Disabilita, cittadinanza, minoranze e senza dimora si possono sovrapporre.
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
