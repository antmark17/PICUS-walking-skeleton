package it.picus.anncsu.api;

/**
 * The three fields the Banco types. {@code province} (sigla, e.g. "NA") and {@code locality} are optional
 * disambiguators.
 */
public record AddressQuery(String municipality, String province, String street, String locality, String civic) {
    public AddressQuery(String municipality, String street, String civic) {
        this(municipality, null, street, null, civic);
    }
}
