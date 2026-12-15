package it.picus.anncsu.application;

import static it.picus.anncsu.application.AddressNormalizer.compact;
import static it.picus.anncsu.application.AddressNormalizer.tokenEquals;
import static it.picus.anncsu.application.AddressNormalizer.tokens;

import it.picus.anncsu.api.AddressLookup;
import it.picus.anncsu.api.AddressQuery;
import it.picus.anncsu.api.AddressResolution;
import it.picus.anncsu.api.ArchiveInfo;
import it.picus.anncsu.api.CivicRef;
import it.picus.anncsu.api.CoordinatePrecision;
import it.picus.anncsu.api.GeoPoint;
import it.picus.anncsu.api.MatchQuality;
import it.picus.anncsu.api.MunicipalityRef;
import it.picus.anncsu.api.ResolutionStatus;
import it.picus.anncsu.api.StreetRef;
import it.picus.anncsu.infrastructure.AnncsuArchive;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Search and resolution over the local ANNCSU archive. Never invents or estimates coordinates. */
@Service
public class AnncsuAddressService implements AddressLookup {

    private static final int MAX_CANDIDATES = 8;
    private static final int STREET_CACHE_SIZE = 64;

    private record MunicipalityEntry(MunicipalityRef ref, String norm, List<String> aliases) {}

    private record StreetEntry(StreetRef ref, String norm, String compact, List<String> tokens, String untyped,
                               String untypedCompact, String localityNorm) {}

    private enum Tier { EXACT(0), NORMALIZED(1), TYPE_OMITTED(2), WORDS(3), PREFIX(4);
        final int rank; Tier(int r) { rank = r; } }

    private record Scored<T>(T item, Tier tier, int extra) {}

    private final AnncsuArchive archive;
    private final Object cacheLock = new Object();
    private JdbcTemplate cachedFor;
    private List<MunicipalityEntry> municipalities;
    private final Map<String, List<StreetEntry>> streetCache = new LinkedHashMap<>(16, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, List<StreetEntry>> e) {
            return size() > STREET_CACHE_SIZE;
        }
    };

    public AnncsuAddressService(AnncsuArchive archive) { this.archive = archive; }

    @Override
    public ArchiveInfo archiveInfo() { return archive.info(); }

    // ---- municipalities ---------------------------------------------------------------------------------------

    @Override
    public List<MunicipalityRef> searchMunicipalities(String text, int limit) {
        JdbcTemplate t = archive.template();
        String q = AddressNormalizer.normalize(text);
        if (t == null || q.isEmpty()) return List.of();
        return rankMunicipalities(t, q, true).stream().limit(clamp(limit)).map(s -> s.item().ref()).toList();
    }

    private List<Scored<MunicipalityEntry>> rankMunicipalities(JdbcTemplate t, String q, boolean allowPrefix) {
        List<String> qt = tokens(q).stream().filter(x -> !AddressNormalizer.isStopword(x)).toList();
        List<Scored<MunicipalityEntry>> out = new ArrayList<>();
        for (MunicipalityEntry m : municipalities(t)) {
            Scored<MunicipalityEntry> best = null;
            for (String name : Stream.concat(Stream.of(m.norm()), m.aliases().stream()).toList()) {
                Tier tier = matchName(q, qt, name, allowPrefix);
                if (tier != null && (best == null || tier.rank < best.tier().rank)) {
                    best = new Scored<>(m, tier, tokens(name).size() - qt.size());
                }
            }
            if (best != null) out.add(best);
        }
        out.sort(Comparator.<Scored<MunicipalityEntry>>comparingInt(s -> s.tier().rank)
                .thenComparingInt(Scored::extra).thenComparing(s -> s.item().norm()));
        return out;
    }

    /** Shared name matcher for municipalities and the street body. */
    private static Tier matchName(String q, List<String> qt, String name, boolean allowPrefix) {
        if (name.equals(q)) return Tier.EXACT;
        List<String> nt = tokens(name);
        if (compact(name).equals(compact(q)) || sameTokens(tokens(q), nt)) return Tier.NORMALIZED;
        if (qt.isEmpty()) return null;
        if (coversAll(qt, nt, false)) return Tier.WORDS;
        if (allowPrefix && coversAll(qt, nt, true)) return Tier.PREFIX;
        return null;
    }

    /** Same words in the same order, where "S" stands for any form of "San/Santa/Sant". */
    private static boolean sameTokens(List<String> qt, List<String> nt) {
        if (qt.size() != nt.size() || qt.isEmpty()) return false;
        for (int i = 0; i < qt.size(); i++) if (!tokenEquals(qt.get(i), nt.get(i))) return false;
        return true;
    }

    /** Every query token matches a distinct stored token (the last may be a prefix when {@code prefixLast}). */
    private static boolean coversAll(List<String> qt, List<String> nt, boolean prefixLast) {
        boolean[] used = new boolean[nt.size()];
        for (int i = 0; i < qt.size(); i++) {
            String tok = qt.get(i);
            boolean last = i == qt.size() - 1;
            boolean found = false;
            for (int j = 0; j < nt.size() && !found; j++) {
                if (used[j]) continue;
                if (tokenEquals(tok, nt.get(j)) || (prefixLast && last && nt.get(j).startsWith(tok))) {
                    used[j] = true;
                    found = true;
                }
            }
            if (!found) return false;
        }
        return true;
    }

    private List<MunicipalityEntry> municipalities(JdbcTemplate t) {
        synchronized (cacheLock) {
            if (cachedFor != t) { cachedFor = t; municipalities = null; streetCache.clear(); }
            if (municipalities == null) {
                Map<String, List<String>> aliases = new LinkedHashMap<>();
                t.query("SELECT istat, name_norm FROM comune_alias",
                        rs -> { aliases.computeIfAbsent(rs.getString(1), k -> new ArrayList<>()).add(rs.getString(2)); });
                municipalities = t.query("SELECT istat, name, name_norm, province_sigla, province_name FROM comune ORDER BY name",
                        (rs, i) -> new MunicipalityEntry(
                                new MunicipalityRef(rs.getString(1), rs.getString(2), rs.getString(4), rs.getString(5)),
                                rs.getString(3), aliases.getOrDefault(rs.getString(1), List.of())));
            }
            return municipalities;
        }
    }

    // ---- streets ----------------------------------------------------------------------------------------------

    @Override
    public List<StreetRef> searchStreets(String municipalityIstat, String text, int limit) {
        JdbcTemplate t = archive.template();
        String q = AddressNormalizer.normalize(text);
        if (t == null || municipalityIstat == null) return List.of();
        List<StreetEntry> all = streets(t, municipalityIstat);
        if (q.isEmpty()) return all.stream().limit(clamp(limit)).map(StreetEntry::ref).toList();
        return rankStreets(all, q, true).stream().limit(clamp(limit)).map(s -> s.item().ref()).toList();
    }

    private List<Scored<StreetEntry>> rankStreets(List<StreetEntry> all, String q, boolean allowPrefix) {
        List<String> qt = tokens(q);
        boolean queryTyped = !qt.isEmpty() && AddressNormalizer.isStreetType(qt.get(0));
        List<String> significant = qt.stream().filter(x -> !AddressNormalizer.isStopword(x)).toList();
        String qc = compact(q);
        List<Scored<StreetEntry>> out = new ArrayList<>();
        for (StreetEntry s : all) {
            Tier tier = null;
            if (s.norm().equals(q)) tier = Tier.EXACT;
            else if (s.compact().equals(qc) || sameTokens(qt, s.tokens())) tier = Tier.NORMALIZED;
            else if (!queryTyped && !s.untyped().isEmpty() && (s.untyped().equals(q) || s.untypedCompact().equals(qc)
                    || sameTokens(qt, tokens(s.untyped())))) tier = Tier.TYPE_OMITTED;
            else if (!significant.isEmpty() && coversAll(significant, s.tokens(), false)) tier = Tier.WORDS;
            else if (allowPrefix && !significant.isEmpty() && coversAll(significant, s.tokens(), true)) tier = Tier.PREFIX;
            if (tier != null) out.add(new Scored<>(s, tier, s.tokens().size() - qt.size()));
        }
        out.sort(Comparator.<Scored<StreetEntry>>comparingInt(s -> s.tier().rank)
                .thenComparingInt(s -> Math.abs(s.extra())).thenComparing(s -> s.item().norm())
                .thenComparingLong(s -> s.item().ref().streetId()));
        return out;
    }

    private List<StreetEntry> streets(JdbcTemplate t, String istat) {
        synchronized (cacheLock) {
            if (cachedFor != t) { cachedFor = t; municipalities = null; streetCache.clear(); }
            List<StreetEntry> cached = streetCache.get(istat);
            if (cached != null) return cached;
        }
        List<StreetEntry> loaded = t.query(
                "SELECT prog, odonimo, norm, localita, civic_count FROM street WHERE istat = ? ORDER BY norm, prog",
                (rs, i) -> {
                    String norm = rs.getString(3);
                    List<String> tk = tokens(norm);
                    String untyped = !tk.isEmpty() && AddressNormalizer.isStreetType(tk.get(0))
                            ? String.join(" ", tk.subList(1, tk.size())) : "";
                    String loc = rs.getString(4);
                    return new StreetEntry(new StreetRef(istat, rs.getLong(1), rs.getString(2), loc, rs.getInt(5)),
                            norm, compact(norm), tk, untyped, compact(untyped), AddressNormalizer.normalize(loc));
                }, istat);
        List<StreetEntry> immutable = Collections.unmodifiableList(loaded);
        synchronized (cacheLock) { streetCache.put(istat, immutable); }
        return immutable;
    }

    // ---- civics -----------------------------------------------------------------------------------------------

    @Override
    public List<CivicRef> searchCivics(String municipalityIstat, long streetId, String text, int limit) {
        JdbcTemplate t = archive.template();
        if (t == null || municipalityIstat == null) return List.of();
        String prefix = AddressNormalizer.compact(AddressNormalizer.normalize(text));
        return civics(t, municipalityIstat, streetId).stream()
                .filter(c -> prefix.isEmpty() || AddressNormalizer.compact(AddressNormalizer.normalize(c.label())).startsWith(prefix))
                .limit(clamp(limit)).toList();
    }

    private record Access(long id, int number, String exponent, String text, Double lon, Double lat, int method) {}

    /** Accesses of a street merged by (number, exponent), numerically ordered. */
    private List<CivicRef> civics(JdbcTemplate t, String istat, long streetId) {
        // implausible positions were nulled at import but the civic is kept, so it resolves without coordinates
        List<Access> rows = t.query(
                "SELECT access_id, civ_num, esp, civ_text, lon, lat, metodo FROM civic WHERE istat = ? AND street_prog = ? "
                + "ORDER BY civ_num, esp, access_id",
                (rs, i) -> new Access(rs.getLong(1), rs.getInt(2), rs.getString(3), rs.getString(4),
                        (Double) rs.getObject(5), (Double) rs.getObject(6), rs.getInt(7)), istat, streetId);
        Map<String, List<Access>> groups = new LinkedHashMap<>();
        for (Access a : rows) groups.computeIfAbsent(a.number() + "|" + a.exponent(), k -> new ArrayList<>()).add(a);
        List<CivicRef> out = new ArrayList<>(groups.size());
        for (List<Access> g : groups.values()) {
            Access first = g.get(0);
            Access best = null;
            for (Access a : g) {
                if (a.lon() == null) continue;
                if (best == null || CoordinatePrecision.fromMethod(a.method()).quality()
                        < CoordinatePrecision.fromMethod(best.method()).quality()) best = a;
            }
            GeoPoint p = best == null ? null
                    : new GeoPoint(best.lat(), best.lon(), CoordinatePrecision.fromMethod(best.method()));
            String label = new AddressNormalizer.ParsedCivic(first.number(), first.exponent()).label();
            out.add(new CivicRef(first.number(), first.exponent(), label, p, g.size()));
        }
        return out;
    }

    // ---- resolution ---------------------------------------------------------------------------------------------

    @Override
    public AddressResolution resolve(AddressQuery q) {
        JdbcTemplate t = archive.template();
        if (t == null) return outcome(ResolutionStatus.ARCHIVE_UNAVAILABLE, "Archivio ANNCSU non disponibile: eseguire l'importazione.", false);
        if (q == null || blank(q.municipality()) || blank(q.street()) || blank(q.civic())) {
            return outcome(ResolutionStatus.INVALID_INPUT, "Comune, strada e numero civico sono obbligatori.", false);
        }
        AddressNormalizer.ParsedCivic civic = AddressNormalizer.parseCivic(q.civic());
        if (civic == null) return outcome(ResolutionStatus.INVALID_INPUT, "Numero civico non riconosciuto: " + q.civic(), false);

        // municipality
        String mq = AddressNormalizer.normalize(q.municipality());
        String province = blank(q.province()) ? null : q.province().trim().toUpperCase();
        List<Scored<MunicipalityEntry>> ms = rankMunicipalities(t, mq, false).stream()
                .filter(s -> province == null || province.equals(s.item().ref().provinceCode())).toList();
        if (ms.isEmpty()) {
            List<MunicipalityRef> sugg = rankMunicipalities(t, mq, true).stream().limit(MAX_CANDIDATES).map(s -> s.item().ref()).toList();
            return new AddressResolution(ResolutionStatus.MUNICIPALITY_NOT_FOUND, null, null, null, null, null, false, 0,
                    sugg, List.of(), List.of(), "Comune non trovato: " + q.municipality());
        }
        List<Scored<MunicipalityEntry>> topM = top(ms);
        if (topM.size() > 1) {
            return new AddressResolution(ResolutionStatus.AMBIGUOUS_MUNICIPALITY, null, null, null, null, null, false, 0,
                    topM.stream().limit(MAX_CANDIDATES).map(s -> s.item().ref()).toList(), List.of(), List.of(),
                    "Piu' comuni corrispondono: specificare la provincia.");
        }
        MunicipalityRef mun = topM.get(0).item().ref();

        // street
        List<StreetEntry> all = streets(t, mun.istatCode());
        List<Scored<StreetEntry>> ss = rankStreets(all, AddressNormalizer.normalize(q.street()), true);
        if (!blank(q.locality())) {
            String loc = AddressNormalizer.normalize(q.locality());
            List<Scored<StreetEntry>> byLoc = ss.stream().filter(s -> s.item().localityNorm().contains(loc)).toList();
            if (!byLoc.isEmpty()) ss = byLoc;
        }
        if (ss.isEmpty()) {
            return new AddressResolution(ResolutionStatus.STREET_NOT_FOUND, mun, null, null, null, null, true, 0,
                    List.of(), List.of(), List.of(), "Strada non trovata in ANNCSU per " + mun.name() + ": " + q.street());
        }
        List<Scored<StreetEntry>> topS = top(ss);
        Tier tier = topS.get(0).tier();
        if (tier.rank > Tier.TYPE_OMITTED.rank || topS.size() > 1) {
            String why = tier.rank > Tier.TYPE_OMITTED.rank
                    ? "Nessuna strada corrisponde esattamente: confermare una delle proposte."
                    : "Piu' strade corrispondono: scegliere quella corretta.";
            return new AddressResolution(ResolutionStatus.AMBIGUOUS_STREET, mun, null, null, null,
                    tier.rank > Tier.TYPE_OMITTED.rank ? MatchQuality.PARTIAL : null, false, 0, List.of(),
                    ss.stream().limit(MAX_CANDIDATES).map(s -> s.item().ref()).toList(), List.of(), why);
        }
        StreetRef street = topS.get(0).item().ref();
        MatchQuality quality = switch (tier) {
            case EXACT -> MatchQuality.EXACT;
            case NORMALIZED -> MatchQuality.NORMALIZED;
            default -> MatchQuality.TYPE_OMITTED;
        };

        // civic
        List<CivicRef> civics = civics(t, mun.istatCode(), street.streetId());
        CivicRef found = civics.stream()
                .filter(c -> c.number() == civic.number() && c.exponent().equals(civic.exponent())).findFirst().orElse(null);
        if (found == null) {
            List<CivicRef> sameNumber = civics.stream().filter(c -> c.number() == civic.number()).limit(MAX_CANDIDATES).toList();
            if (!sameNumber.isEmpty() && civic.exponent().isEmpty()) {
                return new AddressResolution(ResolutionStatus.AMBIGUOUS_CIVIC, mun, street, null, null, quality, false, 0,
                        List.of(), List.of(), sameNumber, "Il civico richiede l'esponente (es. 12/A).");
            }
            return new AddressResolution(ResolutionStatus.CIVIC_NOT_FOUND, mun, street, null, null, quality, true, 0,
                    List.of(), List.of(), sameNumber, "Civico " + civic.label() + " non presente in ANNCSU per " + street.name() + ".");
        }
        int alternatives = Math.max(0, found.accessCount() - 1);
        if (found.point() == null) {
            return new AddressResolution(ResolutionStatus.RESOLVED_NO_COORDINATES, mun, street, found, null, quality, true,
                    alternatives, List.of(), List.of(), List.of(),
                    "Indirizzo riconosciuto ma ANNCSU non dispone di coordinate affidabili.");
        }
        return new AddressResolution(ResolutionStatus.RESOLVED, mun, street, found, found.point(), quality, false,
                alternatives, List.of(), List.of(), List.of(), "Indirizzo riconosciuto.");
    }

    private static <T> List<Scored<T>> top(List<Scored<T>> sorted) {
        Tier best = sorted.get(0).tier();
        return sorted.stream().filter(s -> s.tier() == best).toList();
    }

    private static AddressResolution outcome(ResolutionStatus status, String message, boolean fallback) {
        return new AddressResolution(status, null, null, null, null, null, fallback, 0, List.of(), List.of(), List.of(), message);
    }

    private static boolean blank(String s) { return s == null || s.isBlank(); }

    private static int clamp(int limit) { return Math.max(1, Math.min(limit, 50)); }
}
