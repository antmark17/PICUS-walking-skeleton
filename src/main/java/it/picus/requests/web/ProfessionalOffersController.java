package it.picus.requests.web;

import it.picus.catalog.api.*;
import it.picus.identity.api.*;
import it.picus.matching.api.ProviderKind;
import it.picus.operators.api.*;
import it.picus.providers.api.*;
import it.picus.territory.api.TerritoryUseCases;
import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Presentazione G3: le autorizzazioni e le transizioni restano nei casi d'uso G2. */
@Controller
@RequestMapping("/{area:banco|operator}/professional-offers")
public class ProfessionalOffersController {
    private final ProfessionalOfferUseCases offers;
    private final CatalogUseCases catalog;
    private final MeasureLookup measures;
    private final TerritoryUseCases territories;
    private final OperatorDirectory operators;
    private final CurrentActorProvider actors;

    public ProfessionalOffersController(ProfessionalOfferUseCases offers, CatalogUseCases catalog,
            MeasureLookup measures, TerritoryUseCases territories, OperatorDirectory operators,
            CurrentActorProvider actors) {
        this.offers = offers; this.catalog = catalog; this.measures = measures;
        this.territories = territories; this.operators = operators; this.actors = actors;
    }

    @GetMapping
    public String list(@PathVariable String area, Model model) {
        boolean banco = prepare(area, model);
        var rows = listOffers(banco);
        var measureNames = new HashMap<UUID, String>();
        var operatorNames = new HashMap<UUID, String>();
        var municipalityNames = new HashMap<String, String>();
        territories.listMunicipalities().forEach(m -> municipalityNames.put(m.code(), m.name()));
        rows.forEach(o -> {
            measureNames.put(o.measureId(), measureName(o.measureId()));
            if (banco) operatorNames.put(o.operatorId(), operatorName(o.operatorId()));
        });
        model.addAttribute("offers", rows);
        model.addAttribute("measureNames", measureNames);
        model.addAttribute("operatorNames", operatorNames);
        model.addAttribute("municipalityNames", municipalityNames);
        return "professional-offers/list";
    }

    @GetMapping("/new")
    public String newForm(@PathVariable String area, Model model) {
        boolean banco = prepare(area, model);
        return form(model, banco, null, OptOfferController.OfferForm.empty(), "", "", null);
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable String area, @PathVariable UUID id, Model model) {
        boolean banco = prepare(area, model);
        var o = find(banco, id);
        var data = new OptOfferController.OfferForm(o.measureId().toString(), Long.toString(o.version()),
                o.modes().contains(DeliveryMode.IN_PERSON), o.modes().contains(DeliveryMode.REMOTE),
                o.venue().orElse(""),
                o.availability().stream().map(w -> new OptOfferController.WeekRow(w.day().name(), w.start().toString(), w.end().toString())).toList(),
                o.unavailability().stream().map(u -> new OptOfferController.ExceptionRow(u.from().toString(), u.to().toString())).toList());
        return form(model, banco, o, data, o.municipalityCode().orElse(""), o.operatorId().toString(), null);
    }

    @PostMapping("/new")
    public String create(@PathVariable String area, @RequestParam MultiValueMap<String,String> params,
            Model model, RedirectAttributes flash) {
        boolean banco = prepare(area, model);
        return save(area, banco, null, params, model, flash);
    }

    @PostMapping("/{id}")
    public String update(@PathVariable String area, @PathVariable UUID id,
            @RequestParam MultiValueMap<String,String> params, Model model, RedirectAttributes flash) {
        boolean banco = prepare(area, model);
        var current = find(banco, id);
        if (banco && current.kind() != ProviderKind.PICUS_REMOTE) throw new AccessDeniedException("Offerta gestita dal professionista");
        return save(area, banco, current, params, model, flash);
    }

    private String save(String area, boolean banco, ProfessionalOfferView current, MultiValueMap<String,String> params,
            Model model, RedirectAttributes flash) {
        var data = OptOfferController.OfferForm.parse(params);
        String municipality = Objects.toString(params.getFirst("municipalityCode"), "");
        String operatorId = Objects.toString(params.getFirst("operatorId"), "");
        try {
            var parsed = data.command();
            var command = new ProfessionalOfferCommand(parsed.measureId(), banco ? null : municipality,
                    banco ? Set.of(DeliveryMode.REMOTE) : parsed.modes(), banco ? "" : parsed.venue(),
                    parsed.availability(), parsed.unavailability());
            if (current == null) {
                if (banco) offers.registerRemoteForBanco(UUID.fromString(operatorId), command);
                else offers.submitMine(command);
            } else if (banco) offers.updateForBanco(current.id(), Long.parseLong(data.version()), command);
            else offers.updateMine(current.id(), Long.parseLong(data.version()), command);
            flash.addFlashAttribute("workflowSuccess", "Offerta salvata. È necessaria l'approvazione del Banco.");
            return redirect(area);
        } catch (IllegalArgumentException | DateTimeException ex) {
            return form(model, banco, current, data, municipality, operatorId, "Dati non validi: controlla misura, comune, modalità e intervalli.");
        } catch (IllegalStateException ex) {
            return form(model, banco, current, data, municipality, operatorId, "Offerta non salvata. Verifica lo stato aggiornato prima di riprovare.");
        }
    }

    @PostMapping("/{id}/decision")
    public String decision(@PathVariable String area, @PathVariable UUID id, @RequestParam long version,
            @RequestParam String operation, @RequestParam(required=false) OfferReviewReason reason,
            @RequestParam(defaultValue="false") boolean confirmed, Model model, RedirectAttributes flash) {
        boolean banco = prepare(area, model);
        find(banco, id);
        if (!banco && !"suspend".equals(operation)) throw new AccessDeniedException("Azione riservata al Banco");
        try {
            if (!confirmed) throw new IllegalArgumentException("Conferma obbligatoria");
            switch (operation) {
                case "approve" -> offers.approve(id, version);
                case "reject" -> offers.reject(id, version, reason);
                case "suspend" -> { if (banco) offers.suspendForBanco(id, version); else offers.suspendMine(id, version); }
                default -> throw new IllegalArgumentException("Azione non valida");
            }
            flash.addFlashAttribute("workflowSuccess", "Decisione registrata.");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            flash.addFlashAttribute("workflowError", "Operazione non consentita. Controlla stato, versione e conferma.");
        }
        return redirect(area);
    }

    private boolean prepare(String area, Model model) {
        boolean banco = "banco".equals(area);
        var actor = actors.currentActor();
        if (actor.role() != (banco ? ActorRole.BANCO : ActorRole.OPERATORE)) throw new AccessDeniedException("Area non autorizzata");
        model.addAttribute("banco", banco);
        model.addAttribute("areaName", banco ? "BANCO" : "OPERATORE");
        model.addAttribute("sectionName", banco ? "providers" : "profile");
        model.addAttribute("basePath", "/" + area + "/professional-offers");
        model.addAttribute("accountName", banco ? actor.username() : actor.operatorId().map(this::operatorName).orElse(actor.username()));
        return banco;
    }
    private List<ProfessionalOfferView> listOffers(boolean banco) { return banco ? offers.listForBanco() : offers.listMine(); }
    private ProfessionalOfferView find(boolean banco, UUID id) {
        return listOffers(banco).stream().filter(o -> o.id().equals(id)).findFirst().orElseThrow(ProviderOfferNotFoundException::new);
    }
    private String measureName(UUID id) { return measures.findById(id).map(MeasureView::name).orElse(id.toString()); }
    private String operatorName(UUID id) { return operators.findById(id).map(o -> o.firstName() + " " + o.lastName()).orElse(id.toString()); }
    private static String redirect(String area) { return "redirect:/" + area + "/professional-offers"; }
    private String form(Model model, boolean banco, ProfessionalOfferView current, OptOfferController.OfferForm data,
            String municipality, String operatorId, String error) {
        boolean editable = current == null || !banco || current.kind() == ProviderKind.PICUS_REMOTE;
        model.addAttribute("editable", editable);
        model.addAttribute("offer", current);
        model.addAttribute("formData", data);
        model.addAttribute("municipalityCode", municipality);
        model.addAttribute("selectedOperatorId", operatorId);
        model.addAttribute("measures", catalog.listActiveMeasures().stream().filter(m -> !banco || m.remoteAllowed()).toList());
        var municipalities = territories.listMunicipalities();
        model.addAttribute("municipalities", municipalities);
        model.addAttribute("municipalityName", municipalities.stream()
                .filter(m -> m.code().equals(municipality)).map(m -> m.name())
                .findFirst().orElse(municipality.isBlank() ? "Non assegnato" : municipality));
        model.addAttribute("operators", banco && current == null ? operators.listActive().stream().filter(o -> o.active() && o.personalAccountEligible() && o.type().isPersonalAccountEligible()).toList() : List.of());
        model.addAttribute("measureName", current == null ? "" : measureName(current.measureId()));
        model.addAttribute("operatorName", banco && current != null ? operatorName(current.operatorId()) : "");
        model.addAttribute("days", DayOfWeek.values());
        List<OfferEventView> history = current == null ? List.of() : offers.getHistory(current.id());
        model.addAttribute("history", history);
        var formatter = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
                .withZone(ZoneId.of("Europe/Rome"));
        var historyDates = new HashMap<UUID, String>();
        history.forEach(e -> historyDates.put(e.id(), formatter.format(e.occurredAt())));
        model.addAttribute("historyDates", historyDates);
        model.addAttribute("workflowError", error);
        return "professional-offers/form";
    }
    @ExceptionHandler(ProviderOfferNotFoundException.class) @ResponseStatus(HttpStatus.NOT_FOUND)
    public void missing() {}
}
