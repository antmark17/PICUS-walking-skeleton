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
import java.util.Optional;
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

    // ---- reverse ----------------------------------------------------------------------------------------------

    @Override
    public Optional<NearestCivic> nearest(String istat, double latitude, double longitude, double maxMeters) {
        JdbcTemplate t = archive.template();
        if (t == null || istat == null || !(maxMeters > 0)) return Optional.empty();
        // Bounding box first; the scan is confined to one municipality by the civic index.
        double dLat = maxMeters / 111_000d;
        double scale = Math.max(0.1, Math.cos(Math.toRadians(latitude)));
        double dLon = dLat / scale;
        return t.query("SELECT c.lat, c.lon, s.odonimo, c.civ_num, c.esp FROM civic c "
                + "JOIN street s ON s.istat = c.istat AND s.prog = c.street_prog "
                + "WHERE c.istat = ? AND c.lat BETWEEN ? AND ? AND c.lon BETWEEN ? AND ? "
                + "ORDER BY POWER(c.lat - ?, 2) + POWER((c.lon - ?) * ?, 2) LIMIT 1",
                (rs, i) -> new NearestCivic(rs.getString(3),
                        new AddressNormalizer.ParsedCivic(rs.getInt(4), rs.getString(5)).label(),
                        rs.getDouble(1), rs.getDouble(2), metres(latitude, longitude, rs.getDouble(1), rs.getDouble(2))),
                istat, latitude - dLat, latitude + dLat, longitude - dLon, longitude + dLon, latitude, longitude, scale)
                .stream().filter(c -> c.distanceMeters() <= maxMeters).findFirst();
    }

    @Override
    public Optional<GeoPoint> centre(String istat) {
        JdbcTemplate t = archive.template();
        if (t == null || istat == null) return Optional.empty();
        return t.query("SELECT AVG(lat), AVG(lon) FROM civic WHERE istat = ? AND lat IS NOT NULL",
                (rs, i) -> rs.getObject(1) == null ? null : new GeoPoint(rs.getDouble(1), rs.getDouble(2), null), istat)
                .stream().filter(java.util.Objects::nonNull).findFirst();
    }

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

    /** Outcome of the municipality+street steps: either a failure to return as is, or the identified street. */
    private record StreetPick(AddressResolution failure, MunicipalityRef mun, StreetRef street, MatchQuality quality,
                              CivicRef civic) {}

    private static final int REPRESENTATIVE_MIN_CIVICS = 3;
    private static final double REPRESENTATIVE_MAX_SPREAD_M = 3000;

    @Override
    public AddressResolution resolve(AddressQuery q) {
        JdbcTemplate t = archive.template();
        if (t == null) return outcome(ResolutionStatus.ARCHIVE_UNAVAILABLE, "Archivio ANNCSU non disponibile: eseguire l'importazione.", false);
        if (q == null || blank(q.municipality()) || blank(q.street()) || blank(q.civic())) {
            return outcome(ResolutionStatus.INVALID_INPUT, "Comune, strada e numero civico sono obbligatori.", false);
        }
        AddressNormalizer.ParsedCivic civic = AddressNormalizer.parseCivic(q.civic());
        if (civic == null) return outcome(ResolutionStatus.INVALID_INPUT, "Numero civico non riconosciuto: " + q.civic(), false);

        StreetPick pick = pickStreet(t, q, civic);
        if (pick.failure() != null) return pick.failure();
        MunicipalityRef mun = pick.mun();
        StreetRef street = pick.street();
        MatchQuality quality = pick.quality();

        List<CivicRef> civics = civics(t, mun.istatCode(), street.streetId());
        CivicRef found = pick.civic() != null ? pick.civic() : civics.stream()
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

    @Override
    public AddressResolution resolveStreet(AddressQuery q) {
        JdbcTemplate t = archive.template();
        if (t == null) return outcome(ResolutionStatus.ARCHIVE_UNAVAILABLE, "Archivio ANNCSU non disponibile: eseguire l'importazione.", false);
        if (q == null || blank(q.municipality()) || blank(q.street())) {
            return outcome(ResolutionStatus.INVALID_INPUT, "Comune e strada sono obbligatori.", false);
        }
        StreetPick pick = pickStreet(t, q, null);
        if (pick.failure() != null) return pick.failure();
        return representative(t, pick.mun(), pick.street(), pick.quality());
    }

    /** A position that stands for the whole street: the geolocated civic closest to the median of all of them. */
    private AddressResolution representative(JdbcTemplate t, MunicipalityRef mun, StreetRef street, MatchQuality quality) {
        List<CivicRef> located = civics(t, mun.istatCode(), street.streetId()).stream().filter(c -> c.point() != null).toList();
        if (located.size() >= REPRESENTATIVE_MIN_CIVICS) {
            double[] lats = located.stream().mapToDouble(c -> c.point().latitude()).sorted().toArray();
            double[] lons = located.stream().mapToDouble(c -> c.point().longitude()).sorted().toArray();
            double mLat = lats[lats.length / 2], mLon = lons[lons.length / 2];
            CivicRef best = null;
            double bestD = Double.MAX_VALUE, spread = 0;
            for (CivicRef c : located) {
                double d = metres(mLat, mLon, c.point().latitude(), c.point().longitude());
                spread = Math.max(spread, d);
                if (d < bestD) { bestD = d; best = c; }
            }
            if (spread <= REPRESENTATIVE_MAX_SPREAD_M) {
                return new AddressResolution(ResolutionStatus.RESOLVED_STREET_LEVEL, mun, street, null, best.point(), quality, false, 0,
                        List.of(), List.of(), List.of(), "Posizione rappresentativa della strada (approssimata).");
            }
        }
        return new AddressResolution(ResolutionStatus.RESOLVED_NO_COORDINATES, mun, street, null, null, quality, true, 0,
                List.of(), List.of(), List.of(), "Strada riconosciuta ma con troppo pochi civici georeferenziati, o troppo estesa, per una posizione rappresentativa.");
    }

    /** Municipality then street; with a civic, an ambiguous or misspelt street is settled by the civic only when it is unambiguous. */
    private StreetPick pickStreet(JdbcTemplate t, AddressQuery q, AddressNormalizer.ParsedCivic civic) {
        String mq = AddressNormalizer.normalize(q.municipality());
        String province = blank(q.province()) ? null : q.province().trim().toUpperCase();
        List<Scored<MunicipalityEntry>> ms = rankMunicipalities(t, mq, false).stream()
                .filter(s -> province == null || province.equals(s.item().ref().provinceCode())).toList();
        if (ms.isEmpty()) {
            List<MunicipalityRef> sugg = rankMunicipalities(t, mq, true).stream().limit(MAX_CANDIDATES).map(s -> s.item().ref()).toList();
            return fail(new AddressResolution(ResolutionStatus.MUNICIPALITY_NOT_FOUND, null, null, null, null, null, false, 0,
                    sugg, List.of(), List.of(), "Comune non trovato: " + q.municipality()));
        }
        List<Scored<MunicipalityEntry>> topM = top(ms);
        if (topM.size() > 1) {
            return fail(new AddressResolution(ResolutionStatus.AMBIGUOUS_MUNICIPALITY, null, null, null, null, null, false, 0,
                    topM.stream().limit(MAX_CANDIDATES).map(s -> s.item().ref()).toList(), List.of(), List.of(),
                    "Piu' comuni corrispondono: specificare la provincia."));
        }
        MunicipalityRef mun = topM.get(0).item().ref();

        List<StreetEntry> all = streets(t, mun.istatCode());
        String sq = AddressNormalizer.normalize(q.street());
        List<Scored<StreetEntry>> ss = rankStreets(all, sq, true);
        if (!blank(q.locality())) {
            String loc = AddressNormalizer.normalize(q.locality());
            List<Scored<StreetEntry>> byLoc = ss.stream().filter(s -> s.item().localityNorm().contains(loc)).toList();
            if (!byLoc.isEmpty()) ss = byLoc;
        }
        if (ss.isEmpty()) {
            // a spelling slip or an initial: accept only a single clear winner whose civic exists in the archive
            List<StreetEntry> fuzzy = fuzzyStreets(all, sq, civic != null);
            if (fuzzy.size() == 1 && civic != null) {
                CivicRef c = civicOf(t, mun, fuzzy.get(0).ref(), civic);
                // the civic existing on that street is what verifies the correction (coordinates are not needed for that)
                if (c != null) return new StreetPick(null, mun, fuzzy.get(0).ref(), MatchQuality.FUZZY, c);
            } else if (fuzzy.size() == 1) {
                return new StreetPick(null, mun, fuzzy.get(0).ref(), MatchQuality.FUZZY, null);
            }
            return fail(new AddressResolution(ResolutionStatus.STREET_NOT_FOUND, mun, null, null, null, null, true, 0,
                    List.of(), List.of(), List.of(), "Strada non trovata in ANNCSU per " + mun.name() + ": " + q.street()));
        }
        List<Scored<StreetEntry>> topS = top(ss);
        Tier tier = topS.get(0).tier();
        if (tier.rank > Tier.TYPE_OMITTED.rank || topS.size() > 1) {
            if (civic != null) {
                // the civic settles it only if exactly one candidate street has it, with coordinates
                List<Object[]> hits = new ArrayList<>();
                for (Scored<StreetEntry> cand : (tier.rank > Tier.TYPE_OMITTED.rank ? ss : topS).stream().limit(MAX_CANDIDATES).toList()) {
                    CivicRef c = civicOf(t, mun, cand.item().ref(), civic);
                    if (c != null && c.point() != null) hits.add(new Object[] {cand.item().ref(), c});
                }
                if (hits.size() == 1) return new StreetPick(null, mun, (StreetRef) hits.get(0)[0], MatchQuality.PARTIAL, (CivicRef) hits.get(0)[1]);
            }
            String why = tier.rank > Tier.TYPE_OMITTED.rank
                    ? "Nessuna strada corrisponde esattamente: confermare una delle proposte."
                    : "Piu' strade corrispondono: scegliere quella corretta.";
            return fail(new AddressResolution(ResolutionStatus.AMBIGUOUS_STREET, mun, null, null, null,
                    tier.rank > Tier.TYPE_OMITTED.rank ? MatchQuality.PARTIAL : null, false, 0, List.of(),
                    ss.stream().limit(MAX_CANDIDATES).map(s -> s.item().ref()).toList(), List.of(), why));
        }
        MatchQuality quality = switch (tier) {
            case EXACT -> MatchQuality.EXACT;
            case NORMALIZED -> MatchQuality.NORMALIZED;
            default -> MatchQuality.TYPE_OMITTED;
        };
        return new StreetPick(null, mun, topS.get(0).item().ref(), quality, null);
    }

    private static StreetPick fail(AddressResolution r) { return new StreetPick(r, null, null, null, null); }

    private CivicRef civicOf(JdbcTemplate t, MunicipalityRef mun, StreetRef street, AddressNormalizer.ParsedCivic civic) {
        return civics(t, mun.istatCode(), street.streetId()).stream()
                .filter(c -> c.number() == civic.number() && c.exponent().equals(civic.exponent())).findFirst().orElse(null);
    }

    // ---- fuzzy street matching ----------------------------------------------------------------------------------

    /** Streets that match the query word by word allowing one/two typos in long words and initials; only the best tier of distance. */
    private static List<StreetEntry> fuzzyStreets(List<StreetEntry> all, String q, boolean allowGivenNames) {
        List<String> qt = tokens(q).stream().filter(x -> !AddressNormalizer.isStopword(x) && !AddressNormalizer.isStreetType(x)).toList();
        if (qt.isEmpty()) return List.of();
        int best = Integer.MAX_VALUE;
        List<StreetEntry> out = new ArrayList<>();
        for (StreetEntry s : all) {
            List<String> st = s.tokens().stream().filter(x -> !AddressNormalizer.isStopword(x) && !AddressNormalizer.isStreetType(x)).toList();
            // with a civic to verify the guess, a street may carry up to two extra words (a given name: MARCONO -> GUGLIELMO MARCONI)
            int extra = st.size() - qt.size();
            if (extra < 0 || extra > (allowGivenNames ? 2 : 0)) continue;
            int d = fuzzyDistance(qt, st);
            if (d < 0) continue;               // reached only when no regular tier matched, so 0 means "initials only"
            if (d < best) { best = d; out.clear(); }
            if (d == best) out.add(s);
        }
        return out;
    }

    /** Total edit distance over a one-to-one word assignment, or -1 when some word has no acceptable counterpart. */
    static int fuzzyDistance(List<String> qt, List<String> st) {
        boolean[] used = new boolean[st.size()];
        int total = 0;
        for (String w : qt) {
            int bestJ = -1, bestD = Integer.MAX_VALUE;
            for (int j = 0; j < st.size(); j++) {
                if (used[j]) continue;
                int d = wordDistance(w, st.get(j));
                if (d >= 0 && d < bestD) { bestD = d; bestJ = j; }
            }
            if (bestJ < 0) return -1;
            used[bestJ] = true;
            total += bestD;
        }
        return total;
    }

    private static int wordDistance(String q, String s) {
        if (tokenEquals(q, s)) return 0;
        if (q.length() == 1 && Character.isLetter(q.charAt(0))) return s.startsWith(q) ? 0 : -1;   // "G" for "GIUSEPPE"
        int max = q.length() >= 9 ? 2 : q.length() >= 5 ? 1 : 0;
        if (max == 0 || Math.abs(q.length() - s.length()) > max) return -1;
        int d = levenshtein(q, s);
        return d <= max ? d : -1;
    }

    private static int levenshtein(String a, String b) {
        int[] pp = new int[b.length() + 1], prev = new int[b.length() + 1], cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                cur[j] = Math.min(Math.min(cur[j - 1], prev[j]) + 1, prev[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) cur[j] = Math.min(cur[j], pp[j - 2] + 1);   // adjacent swap
            }
            int[] x = pp; pp = prev; prev = cur; cur = x;
        }
        return prev[b.length()];
    }

    private static double metres(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1), dLon = Math.toRadians(lon2 - lon1);
        double h = Math.pow(Math.sin(dLat / 2), 2) + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.pow(Math.sin(dLon / 2), 2);
        return 2 * 6_371_000 * Math.asin(Math.min(1, Math.sqrt(h)));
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
