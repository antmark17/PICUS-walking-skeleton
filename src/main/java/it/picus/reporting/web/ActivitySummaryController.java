package it.picus.reporting.web;

import it.picus.reporting.api.ActivitySummaryUseCases;
import it.picus.reporting.api.ActivitySummaryUseCases.Filter;
import it.picus.reporting.api.ActivitySummaryUseCases.ProviderCategory;
import it.picus.requests.domain.RequestStatus;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class ActivitySummaryController {
    private final ActivitySummaryUseCases summaries;

    public ActivitySummaryController(ActivitySummaryUseCases summaries) {
        this.summaries = summaries;
    }

    @GetMapping("/banco/summary")
    public String view(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) RequestStatus status, @RequestParam(required = false) UUID measureId,
            @RequestParam(required = false) String municipality, @RequestParam(required = false) ProviderCategory category,
            Model model) {
        var filter = filter(from, to, status, measureId, municipality, category);
        model.addAttribute("filter", filter);
        model.addAttribute("summary", summaries.summarise(filter));
        model.addAttribute("statuses", RequestStatus.values());
        model.addAttribute("categories", ProviderCategory.values());
        model.addAttribute("accountName", "Banco");
        return "banco/summary";
    }

    @GetMapping("/banco/summary/export.csv")
    public ResponseEntity<byte[]> export(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) RequestStatus status, @RequestParam(required = false) UUID measureId,
            @RequestParam(required = false) String municipality, @RequestParam(required = false) ProviderCategory category) {
        var csv = summaries.exportCsv(filter(from, to, status, measureId, municipality, category));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, "text/csv; charset=UTF-8")
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("picus-riepilogo.csv").build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }

    private static Filter filter(LocalDate from, LocalDate to, RequestStatus status, UUID measureId, String municipality,
            ProviderCategory category) {
        return new Filter(from, to, status, measureId,
                municipality == null || municipality.isBlank() ? null : municipality, category);
    }
}
