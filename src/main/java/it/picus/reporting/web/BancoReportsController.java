package it.picus.reporting.web;

import it.picus.catalog.api.CatalogUseCases;
import it.picus.catalog.api.MeasureLookup;
import it.picus.organizations.api.OrganizationLookup;
import it.picus.operators.api.OperatorDirectory;
import it.picus.reporting.api.*;
import java.security.Principal;
import java.util.*;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.server.ResponseStatusException;

@Controller
@RequestMapping("/banco")
public class BancoReportsController {
    private final QuarterlyReportUseCases reports;
    private final OptStatisticsUseCases stats;
    private final OperatorDirectory operators;
    private final OrganizationLookup organizations;
    private final CatalogUseCases catalog;
    private final MeasureLookup measures;
    public BancoReportsController(QuarterlyReportUseCases reports,OptStatisticsUseCases stats,OperatorDirectory operators,OrganizationLookup organizations,CatalogUseCases catalog,MeasureLookup measures){this.reports=reports;this.stats=stats;this.operators=operators;this.organizations=organizations;this.catalog=catalog;this.measures=measures;}
    @GetMapping("/reports")
    public String index(@RequestParam(required=false) Integer year,@RequestParam(required=false) Integer quarter,@RequestParam(required=false) UUID operatorId,@RequestParam(required=false) ReportInboxItemDto.ReceiptState receiptState,@RequestParam(required=false) ReportStatus status,Model model,Principal principal){
        int y=year==null?ReportWebSupport.year():year,q=quarter==null?ReportWebSupport.quarter():quarter;
        period(y,q);var all=reports.listReceived(new ReportFilter(y,q,null,null,null));
        var rows=all.stream().filter(r->operatorId==null||r.operatorId().equals(operatorId)).filter(r->receiptState==null||r.receiptState()==receiptState).filter(r->status==null||r.reportStatus()==status).toList();
        model.addAttribute("rows",rows);model.addAttribute("allOperators",all);model.addAttribute("year",y);model.addAttribute("quarter",q);model.addAttribute("operatorId",operatorId);model.addAttribute("receiptState",receiptState);model.addAttribute("status",status);
        for(var state:ReportInboxItemDto.ReceiptState.values())model.addAttribute(state.name().toLowerCase(Locale.ROOT),all.stream().filter(r->r.receiptState()==state).count());
        ReportWebSupport.account(model,principal);return "banco/reports/index";
    }
    @GetMapping("/reports/{id}")
    public String detail(@PathVariable UUID id,Model model,Principal principal){var report=reports.getReceived(id);populate(report,model,principal);return "banco/reports/detail";}
    @GetMapping("/reports/{id}/revisions")
    public String revisions(@PathVariable UUID id,Model model,Principal principal){var report=reports.getReceived(id);populate(report,model,principal);model.addAttribute("revisions",reports.listRevisions(id));return "banco/reports/revisions";}
    @GetMapping("/reports/{id}/export")
    public ResponseEntity<byte[]> export(@PathVariable UUID id,@RequestParam ReportExportFormat format){return ReportWebSupport.download(reports.export(id,format));}
    @PostMapping("/reports/{id}/start-review")
    public String start(@PathVariable UUID id,@RequestParam long expectedVersion,RedirectAttributes flash){return action(id,flash,()->reports.startReview(id,expectedVersion),"Verifica avviata.");}
    @PostMapping("/reports/{id}/return")
    public String correct(@PathVariable UUID id,@RequestParam long expectedVersion,@RequestParam CorrectionReason reason,RedirectAttributes flash){return action(id,flash,()->reports.returnForCorrection(id,expectedVersion,reason),"Scheda restituita all'operatore con motivazione.");}
    @PostMapping("/reports/{id}/verify")
    public String verify(@PathVariable UUID id,@RequestParam long expectedVersion,@RequestParam(defaultValue="false") boolean confirmed,RedirectAttributes flash){
        if(!confirmed){flash.addFlashAttribute("reportError","Conferma esplicitamente la verifica definitiva.");return redirect(id);}
        return action(id,flash,()->reports.verify(id,expectedVersion),"Scheda verificata definitivamente.");
    }
    @GetMapping("/opt-statistics")
    public String statistics(@RequestParam(required=false) Integer year,@RequestParam(required=false) Integer quarter,@RequestParam(required=false) UUID organizationId,@RequestParam(required=false) UUID measureId,Model model,Principal principal){
        int y=year==null?ReportWebSupport.year():year,q=quarter==null?ReportWebSupport.quarter():quarter;period(y,q);
        var all=stats.listForBanco(new OptStatisticsFilter(y,q,null,null));
        var rows=all.stream().filter(r->organizationId==null||r.organizationId().equals(organizationId)).filter(r->measureId==null||r.measureId().equals(measureId)).toList();
        var names=new LinkedHashMap<UUID,String>();var measureNames=new LinkedHashMap<UUID,String>();catalog.listForBanco().forEach(m->measureNames.put(m.id(),m.name()));
        organizations.listKnown().forEach(o->names.put(o.id(),o.name()));
        all.forEach(r->{names.putIfAbsent(r.organizationId(),organizations.lookup(r.organizationId()).map(o->o.name()).orElse(r.organizationId().toString()));measureNames.putIfAbsent(r.measureId(),measures.findById(r.measureId()).map(m->m.name()).orElse(r.measureId().toString()));});
        model.addAttribute("rows",rows);model.addAttribute("organizationNames",names);model.addAttribute("measureNames",measureNames);model.addAttribute("year",y);model.addAttribute("quarter",q);model.addAttribute("organizationId",organizationId);model.addAttribute("measureId",measureId);ReportWebSupport.account(model,principal);return "banco/reports/opt-statistics";
    }
    @ExceptionHandler(ReportNotFoundException.class) @ResponseStatus(HttpStatus.NOT_FOUND) public void notFound(){}
    private void populate(ReportDetailDto report,Model model,Principal principal){model.addAttribute("report",report);var names=new HashMap<UUID,String>();organizations.listKnown().forEach(o->names.put(o.id(),o.name()));model.addAttribute("organizationNames",names);model.addAttribute("operatorName",operators.findById(report.summary().operatorId()).map(o->o.firstName()+" "+o.lastName()).orElse("Operatore"));ReportWebSupport.account(model,principal);}
    private static void period(int y,int q){if(y<1||y>9999||q<1||q>4)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Periodo non valido");}
    private static String action(UUID id,RedirectAttributes flash,Runnable work,String success){try{work.run();flash.addFlashAttribute("reportSuccess",success);}catch(OptimisticLockingFailureException|IllegalStateException ex){flash.addFlashAttribute("reportError","Stato o versione non aggiornati: verifica i dati prima di riprovare.");}catch(IllegalArgumentException ex){flash.addFlashAttribute("reportError","Dati non validi: operazione non eseguita.");}return redirect(id);}
    private static String redirect(UUID id){return "redirect:/banco/reports/"+id;}
}
