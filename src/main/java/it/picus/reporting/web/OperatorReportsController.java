package it.picus.reporting.web;

import it.picus.catalog.api.*;
import it.picus.reporting.api.*;
import it.picus.territory.api.TerritoryUseCases;
import jakarta.servlet.http.HttpServletResponse;
import java.security.Principal;
import java.time.DateTimeException;
import java.util.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.server.ResponseStatusException;

@Controller
@RequestMapping("/operator/reports")
public class OperatorReportsController {
    private final QuarterlyReportUseCases reports;
    private final CatalogUseCases catalog;
    private final TerritoryUseCases territory;
    private final ObjectProvider<it.picus.reporting.api.MeasureLookup> reportingMeasures;
    private final ObjectProvider<CompletedActivityLookup> completed;

    public OperatorReportsController(QuarterlyReportUseCases reports, CatalogUseCases catalog,
            TerritoryUseCases territory,
            ObjectProvider<it.picus.reporting.api.MeasureLookup> reportingMeasures,
            ObjectProvider<CompletedActivityLookup> completed) {
        this.reports = reports;
        this.catalog = catalog;
        this.territory = territory;
        this.reportingMeasures = reportingMeasures;
        this.completed = completed;
    }

    @GetMapping
    public String index(@RequestParam(required = false) Integer year, @RequestParam(required = false) Integer quarter,
            @RequestParam(required = false) ReportStatus status, Model model, Principal principal) {
        var mine = reports.listMine().stream().filter(r -> year == null || r.year() == year)
                .filter(r -> quarter == null || r.quarter() == quarter)
                .filter(r -> status == null || r.status() == status)
                .sorted(Comparator.comparingInt(ReportSummaryDto::year).thenComparingInt(ReportSummaryDto::quarter)
                        .reversed())
                .toList();
        model.addAttribute("rows", mine);
        model.addAttribute("year", year);
        model.addAttribute("quarter", quarter);
        model.addAttribute("status", status);
        model.addAttribute("currentYear", ReportWebSupport.year());
        model.addAttribute("currentQuarter", ReportWebSupport.quarter());
        ReportWebSupport.account(model, principal);
        return "operator/reports/index";
    }

    @PostMapping
    public String create(@RequestParam int year, @RequestParam int quarter, RedirectAttributes flash) {
        try {
            var row = reports.createDraft(year, quarter);
            return redirect(row.id());
        } catch (IllegalArgumentException ex) {
            flash.addFlashAttribute("reportError", "Periodo non valido: controlla anno e trimestre.");
            return "redirect:/operator/reports";
        }
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable UUID id, Model model, Principal principal) {
        var report = reports.getMine(id);
        return detailView(report, ReportForm.from(report), model, principal, null);
    }

    @PostMapping("/{id}/save")
    public String save(@PathVariable UUID id, @RequestParam MultiValueMap<String, String> params, Model model,
            Principal principal, RedirectAttributes flash, HttpServletResponse response) {
        var original = reports.getMine(id);
        if (!ReportWebSupport.editable(original))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Scheda non modificabile");
        ReportForm form;
        try {
            form = ReportForm.parse(params);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Registro non valido");
        }
        try {
            reports.saveDraft(id, form.command());
            flash.addFlashAttribute("reportSuccess", "Bozza salvata. Conferma l'accuratezza prima dell'invio.");
            return redirect(id);
        } catch (OptimisticLockingFailureException ex) {
            response.setStatus(409);
            return detailView(original, form, model, principal,
                    "Versione non aggiornata. Non sovrascrivere: copia le modifiche e ricarica la scheda.");
        } catch (IllegalArgumentException | DateTimeException ex) {
            response.setStatus(400);
            return detailView(original, form, model, principal,
                    "Controlla date, orari, misure e conteggi. Le modifiche non sono state salvate.");
        } catch (IllegalStateException ex) {
            response.setStatus(409);
            return detailView(original, form, model, principal,
                    "Stato o servizio non disponibile. Le modifiche non sono state salvate.");
        }
    }

    @PostMapping("/{id}/submit")
    public String submit(@PathVariable UUID id, @RequestParam long expectedVersion,
            @RequestParam(defaultValue = "false") boolean accuracyConfirmed, RedirectAttributes flash) {
        try {
            reports.submit(id, expectedVersion, accuracyConfirmed);
            flash.addFlashAttribute("reportSuccess", "Scheda trasmessa al Banco. Revisione registrata.");
        } catch (OptimisticLockingFailureException | IllegalStateException ex) {
            flash.addFlashAttribute("reportError", "Versione o stato non aggiornato. Nessun invio confermato.");
        } catch (IllegalArgumentException ex) {

            flash.addFlashAttribute(
                    "reportError",
                    "Completa eventuali orari finali mancanti, "
                            + "controlla la scheda e conferma "
                            + "l'accuratezza dei dati. "
                            + "Nessun invio effettuato.");
        }
        return redirect(id);
    }

    @GetMapping("/{id}/import")
    public String importPage(@PathVariable UUID id, Model model, Principal principal, HttpServletResponse response) {
        return importView(id, model, principal, response, null, null);
    }

    @PostMapping("/{id}/import")
    public String importSelected(@PathVariable UUID id, @RequestParam MultiValueMap<String, String> params, Model model,
            Principal principal, HttpServletResponse response, RedirectAttributes flash) {
        try {
            var result = reports.importActivities(id, ReportForm.importCommand(params));
            flash.addFlashAttribute("reportSuccess", "Importate: " + result.importedAppointmentIds().size()
                    + " · Già presenti: " + result.skippedAppointmentIds().size());
            return redirect(id);
        } catch (OptimisticLockingFailureException ex) {
            response.setStatus(409);
            return importView(id, model, principal, response,
                    "Dati cambiati: ricarica la selezione prima di riprovare.", params);
        } catch (IllegalArgumentException ex) {
            response.setStatus(400);
            return importView(id, model, principal, response,
                    "Selezione o conteggi non validi. Nessuna importazione confermata.", params);
        } catch (IllegalStateException ex) {
            response.setStatus(409);
            return importView(id, model, principal, response,
                    "Importazione non disponibile. Nessuna importazione confermata.", params);
        }
    }

    @GetMapping("/{id}/revisions")
    public String revisions(@PathVariable UUID id, Model model, Principal principal) {
        var report = reports.getMine(id);
        model.addAttribute("report", report);
        model.addAttribute("revisions", reports.listRevisions(id));
        ReportWebSupport.account(model, principal);
        return "operator/reports/revisions";
    }

    @GetMapping("/{id}/export")
    public ResponseEntity<byte[]> export(@PathVariable UUID id, @RequestParam ReportExportFormat format) {
        return ReportWebSupport.download(reports.export(id, format));
    }

    @ExceptionHandler(ReportNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public void notFound() {
    }

    private String detailView(ReportDetailDto report, ReportForm form, Model model, Principal principal, String error) {
        var editable = ReportWebSupport.editable(report);
        List<MeasureView> measures = List.of();
        boolean catalogAvailable = false;
        if (editable) {
            try {
                measures = catalog.listActiveMeasures();
                catalogAvailable = reportingMeasures.getIfAvailable() != null;
            } catch (AccessDeniedException ex) {
                /* Catalogo non disponibile per l'attore corrente. */}
        }
        model.addAttribute("report", report);
        model.addAttribute("unsavedForm", error != null);
        model.addAttribute("formData", form);
        model.addAttribute("editable", editable);
        model.addAttribute("measures", measures);
        model.addAttribute("catalogAvailable", catalogAvailable);
        var municipalities = editable ? territory.listMunicipalities()
                : List.<it.picus.territory.api.MunicipalityView>of();
        model.addAttribute("municipalities", municipalities);
        model.addAttribute("measureIds", measures.stream().map(m -> m.id().toString()).toList());
        model.addAttribute("municipalityNames", municipalities.stream().map(m -> m.name()).toList());
        model.addAttribute("importAvailable", completed.getIfAvailable() != null);
        var descriptions = new LinkedHashMap<String, String>();
        report.activities().forEach(a -> descriptions.put(a.measureId().toString(), a.measureDescription()));
        model.addAttribute("measureDescriptions", descriptions);
        var imported = new HashMap<String, ReportActivityDto>();
        report.activities().stream().filter(a -> a.origin() == ActivityOrigin.PICUS)
                .forEach(a -> imported.put(a.id().toString(), a));
        model.addAttribute("importedDetails", imported);
        if (error != null)
            model.addAttribute("reportError", error);
        ReportWebSupport.account(model, principal);
        return "operator/reports/detail";
    }

    private String importView(UUID id, Model model, Principal principal, HttpServletResponse response, String error,
            MultiValueMap<String, String> values) {
        var report = reports.getMine(id);
        if (!ReportWebSupport.editable(report))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Scheda non modificabile");
        boolean available = completed.getIfAvailable() != null;
        List<CompletedActivityDto> items = List.of();
        if (available) {
            try {
                items = reports.listImportableActivities(id);
            } catch (IllegalStateException ex) {
                available = false;
            }
        }
        if (!available) {
            response.setStatus(503);
            error = "Servizio delle prestazioni completate non disponibile: collegamento G1/G2 da completare.";
        }
        model.addAttribute("importVersion", values == null ? Objects.toString(report.summary().version(), "")
                : ReportForm.value(values, "expectedVersion"));
        model.addAttribute("report", report);
        model.addAttribute("items", items);
        model.addAttribute("available", available);
        model.addAttribute("reportError", error);
        model.addAttribute("selected", values == null ? List.of() : values.getOrDefault("selected", List.of()));
        var counts = new HashMap<String, String>();
        var types = new HashMap<String, String>();
        for (var item : items) {
            String key = item.appointmentId().toString();
            counts.put(key, values == null ? "0" : ReportForm.value(values, "count_" + key));
            types.put(key, values == null ? "INDIVIDUAL" : ReportForm.value(values, "type_" + key));
        }
        model.addAttribute("counts", counts);
        model.addAttribute("types", types);
        ReportWebSupport.account(model, principal);
        return "operator/reports/import";
    }

    private static String redirect(UUID id) {
        return "redirect:/operator/reports/" + id;
    }
}
