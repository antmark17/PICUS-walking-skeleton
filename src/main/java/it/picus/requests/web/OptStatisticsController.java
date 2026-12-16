package it.picus.requests.web;

import it.picus.catalog.api.MeasureLookup;
import it.picus.identity.api.CurrentActorProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import it.picus.providers.api.ProviderOfferUseCases;
import it.picus.reporting.api.*;
import java.security.Principal;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/opt/statistics")
public class OptStatisticsController {
    private final OptStatisticsUseCases statistics;
    private final ProviderOfferUseCases offers;
    private final MeasureLookup catalog;
    private final ObjectProvider<it.picus.reporting.api.MeasureLookup> reportingMeasures;
    private final ObjectProvider<OptMeasureEligibilityLookup> eligibility;
    private final CurrentActorProvider actors;
    private final Clock clock;
    public OptStatisticsController(OptStatisticsUseCases statistics,ProviderOfferUseCases offers,MeasureLookup catalog,
            ObjectProvider<it.picus.reporting.api.MeasureLookup> reportingMeasures,ObjectProvider<OptMeasureEligibilityLookup> eligibility,CurrentActorProvider actors,@Qualifier("reportingClock") Clock clock){
        this.statistics=statistics;this.offers=offers;this.catalog=catalog;this.reportingMeasures=reportingMeasures;this.eligibility=eligibility;this.actors=actors;this.clock=clock;
    }
    @GetMapping
    public String list(@RequestParam(name="year",required=false) Integer year,
            @RequestParam(name="quarter",required=false) Integer quarter,
            @RequestParam(name="measureId",defaultValue="") String measureId,
            @RequestParam(name="compile",defaultValue="false") boolean compile,
            Model model,Principal principal){
        var today=LocalDate.now(clock.withZone(ZoneId.of("Europe/Rome")));
        int y=year==null?today.getYear():year;
        int q=quarter==null?(today.getMonthValue()-1)/3+1:quarter;
        if(y<1||y>9999||q<1||q>4)throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST,"Periodo non valido");
        var data=StatisticsForm.forPeriod(y,q,measureId);
        if(compile&&!measureId.isBlank()){
            var existing=statistics.listMine().stream().filter(r->r.year()==y&&r.quarter()==q&&r.measureId().toString().equals(measureId)).findFirst();
            if(existing.isPresent())data=StatisticsForm.from(existing.get());
        }
        return view(model,principal,data,null,compile&&!measureId.isBlank());
    }
    @GetMapping("/{id}")
    public String edit(@PathVariable UUID id,Model model,Principal principal){
        var row=statistics.listMine().stream().filter(r->r.id().equals(id)).findFirst().orElseThrow(()->new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND,"Registrazione non disponibile"));
        return view(model,principal,StatisticsForm.from(row),null,true);
    }
    @PostMapping
    public String save(@RequestParam MultiValueMap<String,String> params,Model model,Principal principal,RedirectAttributes flash){
        var data=StatisticsForm.parse(params);
        if(!available())return view(model,principal,data,"Salvataggio temporaneamente non disponibile.",true);
        try{
            var counts=data.toStatistics();
            statistics.saveForMeasure(UUID.fromString(data.measureId()),Integer.parseInt(data.year()),Integer.parseInt(data.quarter()),new SaveOptStatisticsCommand(data.version(),counts));
            flash.addFlashAttribute("workflowSuccess","Conteggi salvati.");
            flash.addAttribute("year",data.year());flash.addAttribute("quarter",data.quarter());flash.addAttribute("measureId",data.measureId());
            return "redirect:/opt/statistics";
        }catch(OptimisticLockingFailureException ex){return view(model,principal,data,"Versione non aggiornata. Apri nuovamente la registrazione prima di salvare.",true);}
         catch(IllegalArgumentException ex){return view(model,principal,data,"Controlla periodo e conteggi: ogni categoria non può superare il totale. Donne e uomini devono quadrare se dichiarati; tutte le fasce di età devono essere compilate insieme e non superare il totale.",true);}
         catch(IllegalStateException ex){return view(model,principal,data,"Servizio o operazione non disponibile. Nessun salvataggio confermato.",true);}
    }
    private boolean available(){return reportingMeasures.getIfAvailable()!=null&&eligibility.getIfAvailable()!=null;}
    private String view(Model model,Principal principal,StatisticsForm data,String error,boolean showEditor){
        var rows=statistics.listMine();var options=new LinkedHashMap<UUID,String>();
        offers.listMine().forEach(o->catalog.findById(o.measureId()).ifPresent(m->options.put(m.id(),m.name())));
        rows.forEach(r->options.putIfAbsent(r.measureId(),catalog.findById(r.measureId()).map(m->m.name()).orElse(r.measureId().toString())));
        var eligibleOptions=new LinkedHashMap<UUID,String>();
        if(available()) {
            var organizationId=actors.currentActor().organizationId().orElseThrow();
            try {
                int year=Integer.parseInt(data.year()),quarter=Integer.parseInt(data.quarter());
                if(year>=1&&year<=9999&&quarter>=1&&quarter<=4 && !LocalDate.of(year,(quarter-1)*3+1,1).isAfter(LocalDate.now(clock.withZone(ZoneId.of("Europe/Rome"))))) {
                    var lookup=eligibility.getIfAvailable();
                    options.forEach((id,name)->{if(lookup.isReportable(organizationId,id,year,quarter))eligibleOptions.put(id,name);});
                }
            } catch(NumberFormatException ignored) { /* Il form conserva i valori non validi e non abilita la compilazione. */ }
        }
        boolean canCompile=eligibleOptions.keySet().stream().anyMatch(id->id.toString().equals(data.measureId()));
        model.addAttribute("eligibleMeasureNames",eligibleOptions);
        model.addAttribute("canCompile",canCompile);
        model.addAttribute("statisticsRows",rows.stream().filter(r->Integer.toString(r.year()).equals(data.year())&&Integer.toString(r.quarter()).equals(data.quarter())&&(data.measureId().isBlank()||r.measureId().toString().equals(data.measureId()))).toList());
        model.addAttribute("showEditor",showEditor);model.addAttribute("measureNames",options);model.addAttribute("statsForm",data);
        model.addAttribute("selectedMeasureName",options.entrySet().stream().filter(e->e.getKey().toString().equals(data.measureId())).map(Map.Entry::getValue).findFirst().orElse(data.measureId()));
        model.addAttribute("statisticsAvailable",available());model.addAttribute("workflowError",error);model.addAttribute("accountName",principal==null?"OPT":principal.getName());return "opt/statistics";
    }
    public record StatisticsForm(String measureId,String year,String quarter,String expectedVersion,String totalDistinctBeneficiaries,String withDisability,String thirdCountryNationals,String foreignersAndMinorities,String homeless,String minors,String adults18To64,String seniors65Plus,String familyUnits,String women,String men,String adults18To29,String adults30To64,String seniorsOver65){
        static StatisticsForm empty(LocalDate today){return forPeriod(today.getYear(),(today.getMonthValue()-1)/3+1,"");}
        static StatisticsForm forPeriod(int year,int quarter,String measureId){return new StatisticsForm(measureId,Integer.toString(year),Integer.toString(quarter),"","0","0","0","0","0","","","","","","","","","");}
        static StatisticsForm from(OptMeasureStatisticsDto row){var s=row.statistics();return new StatisticsForm(row.measureId().toString(),Integer.toString(row.year()),Integer.toString(row.quarter()),Long.toString(row.version()),Integer.toString(s.totalDistinctBeneficiaries()),Integer.toString(s.withDisability()),Integer.toString(s.thirdCountryNationals()),Integer.toString(s.foreignersAndMinorities()),Integer.toString(s.homeless()),Objects.toString(s.minors(),""),Objects.toString(s.adults18To64(),""),Objects.toString(s.seniors65Plus(),""),Objects.toString(s.familyUnits(),""),Objects.toString(s.women(),""),Objects.toString(s.men(),""),Objects.toString(s.adults18To29(),""),Objects.toString(s.adults30To64(),""),Objects.toString(s.seniorsOver65(),""));}
        static StatisticsForm parse(MultiValueMap<String,String> p){return new StatisticsForm(value(p,"measureId"),value(p,"year"),value(p,"quarter"),value(p,"expectedVersion"),value(p,"totalDistinctBeneficiaries"),value(p,"withDisability"),value(p,"thirdCountryNationals"),value(p,"foreignersAndMinorities"),value(p,"homeless"),value(p,"minors"),value(p,"adults18To64"),value(p,"seniors65Plus"),value(p,"familyUnits"),value(p,"women"),value(p,"men"),value(p,"adults18To29"),value(p,"adults30To64"),value(p,"seniorsOver65"));}
        private static String value(MultiValueMap<String,String> p,String key){return Objects.toString(p.getFirst(key),"");}
        private static Integer optional(String v){return v.isBlank()?null:Integer.valueOf(v);}
        Long version(){return expectedVersion.isBlank()?null:Long.valueOf(expectedVersion);}
        BeneficiaryStatisticsDto toStatistics(){return new BeneficiaryStatisticsDto(Integer.parseInt(totalDistinctBeneficiaries),Integer.parseInt(withDisability),Integer.parseInt(thirdCountryNationals),Integer.parseInt(foreignersAndMinorities),Integer.parseInt(homeless),optional(minors),optional(adults18To64),optional(seniors65Plus),optional(familyUnits),optional(women),optional(men),optional(adults18To29),optional(adults30To64),optional(seniorsOver65));}
    }
}
