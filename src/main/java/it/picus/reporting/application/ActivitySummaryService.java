package it.picus.reporting.application;

import it.picus.catalog.api.CatalogUseCases;
import it.picus.catalog.api.MeasureView;
import it.picus.identity.api.ActorRole;
import it.picus.identity.api.CurrentActorProvider;
import it.picus.matching.api.ProviderKey;
import it.picus.operators.api.OperatorDirectory;
import it.picus.operators.api.OperatorType;
import it.picus.reporting.api.ActivitySummaryUseCases;
import it.picus.requests.api.RequestUseCases;
import it.picus.requests.api.RequestView;
import it.picus.requests.api.ServingProviderLookup;
import it.picus.requests.domain.RequestStatus;
import it.picus.territory.api.MunicipalityView;
import it.picus.territory.api.TerritoryLookup;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Function;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ActivitySummaryService implements ActivitySummaryUseCases {
    private static final ZoneId ROME = ZoneId.of("Europe/Rome");
    private static final String NO_TOWN = "Comune non indicato";

    private final CurrentActorProvider actors;
    private final RequestUseCases requests;
    private final ServingProviderLookup providers;
    private final OperatorDirectory operators;
    private final CatalogUseCases catalog;
    private final TerritoryLookup territories;

    public ActivitySummaryService(CurrentActorProvider actors, RequestUseCases requests, ServingProviderLookup providers,
            OperatorDirectory operators, CatalogUseCases catalog, TerritoryLookup territories) {
        this.actors = actors;
        this.requests = requests;
        this.providers = providers;
        this.operators = operators;
        this.catalog = catalog;
        this.territories = territories;
    }

    private record Fact(RequestView request, String measure, String townCode, String town, ProviderCategory category) {
        boolean completed() { return request.status() == RequestStatus.COMPLETATA; }
    }

    private record Data(List<Fact> facts, List<MeasureView> measures) {}

    @Override public Summary summarise(Filter filter) {
        var data = load();
        var selected = data.facts().stream().filter(f -> matches(f, filter)).toList();
        var byStatus = new ArrayList<Row>();
        for (RequestStatus status : RequestStatus.values()) {
            if (filter.status() == null || filter.status() == status) {
                byStatus.add(row(statusLabel(status), selected.stream().filter(f -> f.request().status() == status).toList()));
            }
        }
        // Ogni misura attiva del catalogo compare anche a zero; quelle disattivate solo se hanno richieste.
        var byMeasure = new LinkedHashMap<String, List<Fact>>();
        data.measures().stream().filter(m -> m.active() && (filter.measureId() == null || filter.measureId().equals(m.id())))
                .forEach(m -> byMeasure.put(m.name(), new ArrayList<>()));
        selected.forEach(f -> byMeasure.computeIfAbsent(f.measure(), k -> new ArrayList<>()).add(f));
        var towns = new TreeMap<String, String>();
        data.facts().forEach(f -> { if (f.townCode() != null) towns.put(f.town(), f.townCode()); });
        return new Summary(selected.size(), selected.stream().filter(Fact::completed).count(), byStatus,
                byMeasure.entrySet().stream().map(e -> row(e.getKey(), e.getValue()))
                        .sorted(Comparator.comparingLong(Row::registered).reversed().thenComparing(Row::label)).toList(),
                group(selected, Fact::town), group(selected, f -> f.category().label()),
                data.measures().stream().map(m -> new Option(m.id().toString(), m.name()))
                        .sorted(Comparator.comparing(Option::label)).toList(),
                towns.entrySet().stream().map(e -> new Option(e.getValue(), e.getKey())).toList());
    }

    @Override public String exportCsv(Filter filter) {
        var summary = summarise(filter);
        var out = new StringBuilder("\uFEFF");
        line(out, "PICUS", "Riepilogo aggregato delle richieste registrate");
        line(out, "Prodotto il", DateTimeFormatter.ofPattern("dd/MM/yyyy").format(LocalDate.now(ROME)));
        line(out, "Filtri", describe(filter, summary));
        line(out, "Raggruppamento", "Voce", "Richieste registrate", "Prestazioni confermate dal Banco");
        line(out, "Totale", "Tutte le richieste filtrate", summary.registered(), summary.completed());
        section(out, "Stato", summary.byStatus());
        section(out, "Misura", summary.byMeasure());
        section(out, "Comune della OPT richiedente", summary.byMunicipality());
        section(out, "Categoria erogatore", summary.byProvider());
        return out.toString();
    }

    private String describe(Filter filter, Summary summary) {
        var parts = new ArrayList<String>();
        var day = DateTimeFormatter.ofPattern("dd/MM/yyyy");
        if (filter.from() != null) parts.add("Dal " + day.format(filter.from()));
        if (filter.to() != null) parts.add("Al " + day.format(filter.to()));
        if (filter.status() != null) parts.add("Stato: " + statusLabel(filter.status()));
        if (filter.measureId() != null) parts.add("Misura: " + label(summary.measures(), filter.measureId().toString()));
        if (filter.municipalityCode() != null) parts.add("Comune: " + label(summary.municipalities(), filter.municipalityCode()));
        if (filter.category() != null) parts.add("Erogatore: " + filter.category().label());
        return parts.isEmpty() ? "Nessuno" : String.join(", ", parts);
    }

    private static String label(List<Option> options, String value) {
        return options.stream().filter(o -> o.value().equals(value)).map(Option::label).findFirst().orElse(value);
    }

    private static void section(StringBuilder out, String name, List<Row> rows) {
        rows.forEach(r -> line(out, name, r.label(), r.registered(), r.completed()));
    }

    private static void line(StringBuilder out, Object... cells) {
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) out.append(';');
            String value = String.valueOf(cells[i]);
            // Un foglio di calcolo non deve interpretare un nome come formula.
            boolean formula = !value.isEmpty() && "=+-@\t\r".indexOf(value.charAt(0)) >= 0;
            if (formula) value = "'" + value;
            if (formula || value.matches("(?s).*[;\"\r\n].*")) value = '"' + value.replace("\"", "\"\"") + '"';
            out.append(value);
        }
        out.append("\r\n");
    }

    private static List<Row> group(List<Fact> facts, Function<Fact, String> key) {
        var groups = new TreeMap<String, List<Fact>>();
        facts.forEach(f -> groups.computeIfAbsent(key.apply(f), k -> new ArrayList<>()).add(f));
        return groups.entrySet().stream().map(e -> row(e.getKey(), e.getValue()))
                .sorted(Comparator.comparingLong(Row::registered).reversed().thenComparing(Row::label)).toList();
    }

    private static Row row(String label, List<Fact> facts) {
        return new Row(label, facts.size(), facts.stream().filter(Fact::completed).count());
    }

    private static boolean matches(Fact fact, Filter filter) {
        var day = fact.request().createdAt().atZone(ROME).toLocalDate();
        return (filter.from() == null || !day.isBefore(filter.from()))
                && (filter.to() == null || !day.isAfter(filter.to()))
                && (filter.status() == null || fact.request().status() == filter.status())
                && (filter.measureId() == null || fact.request().measureId().map(filter.measureId()::equals).orElse(false))
                && (filter.municipalityCode() == null || filter.municipalityCode().equals(fact.townCode()))
                && (filter.category() == null || fact.category() == filter.category());
    }

    private Data load() {
        if (actors.currentActor().role() != ActorRole.BANCO) {
            throw new AccessDeniedException("Riepiloghi riservati al Banco");
        }
        var measures = catalog.listForBanco();
        var names = new HashMap<UUID, String>();
        measures.forEach(m -> names.put(m.id(), m.name()));
        var serving = providers.servingProviders();
        var towns = new HashMap<UUID, Optional<String>>();
        var townNames = new HashMap<String, String>();
        var operatorTypes = new HashMap<UUID, ProviderCategory>();
        var facts = new ArrayList<Fact>();
        for (RequestView request : requests.listForBanco()) {
            String code = towns.computeIfAbsent(request.organizationId(), territories::findOptMunicipalityCode).orElse(null);
            String town = code == null ? NO_TOWN : townNames.computeIfAbsent(code, c -> territories.findMunicipality(c)
                    .map(MunicipalityView::name).orElse(c));
            ProviderKey key = serving.get(request.id());
            var category = key == null ? ProviderCategory.NON_ASSEGNATA : switch (key.kind()) {
                case OPT -> ProviderCategory.OPT;
                case PICUS_REMOTE -> ProviderCategory.CENTRO_PICUS;
                case PROGRAM_OPERATOR -> operatorTypes.computeIfAbsent(key.id(), id -> operators.findById(id)
                        .filter(o -> o.type() == OperatorType.INTERNO_BANCO)
                        .map(o -> ProviderCategory.OPERATORE_INTERNO).orElse(ProviderCategory.OPERATORE_ESTERNO));
            };
            String measure = request.measureId().map(names::get).orElse(request.misuraRichiesta());
            facts.add(new Fact(request, measure, code, town, category));
        }
        return new Data(facts, measures);
    }

    private static String statusLabel(RequestStatus status) {
        return switch (status) {
            case DA_VALUTARE -> "Da valutare";
            case IN_ELABORAZIONE -> "In elaborazione";
            case COMPLETATA -> "Completata";
            case ANNULLATA -> "Annullata";
            case RIFIUTATA -> "Rifiutata";
        };
    }
}
