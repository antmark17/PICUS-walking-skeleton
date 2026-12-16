package it.picus.organizations.official;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** The published list plus what the publisher declares about it, so discrepancies can be reported instead of hidden. */
public record OfficialOptDataset(String source, String filter, String extractedAt, int declaredTotal, boolean declaredComplete,
                                 Map<String, Integer> declaredPerProvince, List<OfficialOptRecord> records, String sha256) {

    public static OfficialOptDataset read(InputStream in) throws IOException {
        byte[] bytes = in.readAllBytes();
        try {
            JsonNode root = new ObjectMapper().readTree(bytes);
            List<OfficialOptRecord> records = new ArrayList<>();
            for (JsonNode n : root.path("organizzazioni")) {
                records.add(new OfficialOptRecord(clean(n.path("denominazione").asText("")), clean(n.path("comune").asText("")),
                        clean(n.path("provincia").asText("")), clean(n.path("indirizzo").asText("")), n.path("pagina_fonte").asInt(0)));
            }
            Map<String, Integer> perProvince = new TreeMap<>();
            root.path("per_provincia").fields().forEachRemaining(e -> perProvince.put(e.getKey(), e.getValue().asInt()));
            return new OfficialOptDataset(root.path("fonte").asText(""), root.path("filtro").asText(""),
                    root.path("estratto_il").asText(""), root.path("totale_organizzazioni").asInt(-1),
                    root.path("elenco_completo").asBoolean(false), perProvince, List.copyOf(records),
                    HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Trims, collapses whitespace and turns the source's backtick (used as an accent: SOCIETA`) into an apostrophe. */
    static String clean(String s) { return s.replace('`', '\'').replaceAll("\\s+", " ").trim(); }
}
