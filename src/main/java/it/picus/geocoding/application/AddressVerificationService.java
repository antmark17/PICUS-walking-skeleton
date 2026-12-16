package it.picus.geocoding.application;

import it.picus.anncsu.api.AddressQuery;
import it.picus.geocoding.api.AddressLocator;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Browser-facing verification: local ANNCSU first, Geoapify only as fallback, results cached by the fallback. */
@Service
public class AddressVerificationService {

    private static final Logger LOG = LoggerFactory.getLogger(AddressVerificationService.class);
    private final AddressLocator locator;

    public AddressVerificationService(AddressLocator locator) { this.locator = locator; }

    public AddressVerification verify(String municipality, String province, String street, String civic) {
        if (blank(municipality) || blank(street) || blank(civic)) return AddressVerification.idle("Completa comune, strada e civico.");
        try {
            return AddressVerification.from(locator.locate(new AddressQuery(municipality, blankToNull(province), street, null, civic)));
        } catch (RuntimeException e) {
            LOG.warn("Verifica indirizzo non riuscita: {}", e.getClass().getSimpleName());
            return new AddressVerification("unverified", "UNAVAILABLE", "NONE",
                    "Verifica non disponibile al momento: puoi salvare comunque.", List.of());
        }
    }

    private static boolean blank(String s) { return s == null || s.isBlank(); }

    private static String blankToNull(String s) { return blank(s) ? null : s.trim(); }
}
