
package it.picus.operators.api;

/**
 * Tipologie professionali degli operatori PICUS.
 */
public enum OperatorType {

    INTERNO_BANCO,
    ESTERNO_BANCO,
    ESTERNO_OPT;

    /**
     * Indica se la tipologia consente
     * il possesso di un account personale.
     */
    public boolean isPersonalAccountEligible() {
        return this == INTERNO_BANCO
                || this == ESTERNO_BANCO;
    }
}
