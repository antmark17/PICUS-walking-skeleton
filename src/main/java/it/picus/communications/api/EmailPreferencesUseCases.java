package it.picus.communications.api;

/** US-COM-04: ogni titolare di account gestisce il proprio indirizzo e le proprie preferenze. */
public interface EmailPreferencesUseCases {
    record Settings(String address, boolean verified, boolean communications, boolean proposals, boolean deliveryConfigured) {}

    Settings mine();

    /** Registra un indirizzo da verificare: finche non e confermato non riceve notifiche. */
    void changeAddress(String address);

    void resendVerification();

    void changePreferences(boolean communications, boolean proposals);

    void removeAddress();

    /** Conferma con il collegamento ricevuto; vale una volta sola e scade. */
    boolean confirm(String token);
}
