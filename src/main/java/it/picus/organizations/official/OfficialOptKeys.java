package it.picus.organizations.official;

import it.picus.anncsu.application.AddressNormalizer;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

/** Stable identity of an official OPT: derived from name and comune only, so it is the same on every installation. */
public final class OfficialOptKeys {

    public static final String ORIGIN = "OFFICIAL_BANCO_CAMPANIA";
    private static final String NAMESPACE = "picus:official-opt:v1:";
    private static final Map<String, String> PROVINCE_CODES = Map.of(
            "avellino", "AV", "benevento", "BN", "caserta", "CE", "napoli", "NA", "salerno", "SA", "potenza", "PZ");

    private OfficialOptKeys() {}

    public static String key(String name, String city) {
        return AddressNormalizer.normalize(name) + "|" + AddressNormalizer.normalize(city);
    }

    public static UUID id(String key) {
        return UUID.nameUUIDFromBytes((NAMESPACE + key).getBytes(StandardCharsets.UTF_8));
    }

    public static UUID id(OfficialOptRecord r) { return id(key(r.name(), r.city())); }

    /** Sigla from the province name used by the source; null when unknown. */
    public static String provinceCode(String provinceName) {
        return provinceName == null ? null : PROVINCE_CODES.get(provinceName.trim().toLowerCase(java.util.Locale.ROOT));
    }
}
