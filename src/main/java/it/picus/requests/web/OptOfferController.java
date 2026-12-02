package it.picus.requests.web;

import it.picus.catalog.api.*;
import it.picus.providers.api.*;
import it.picus.territory.api.TerritoryUseCases;
import java.security.Principal;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.http.HttpStatus;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/opt/measures")
public class OptOfferController {
    private final CatalogUseCases catalog;
    private final MeasureLookup lookup;
    private final ProviderOfferUseCases offers;
    private final TerritoryUseCases territories;
    public OptOfferController(CatalogUseCases catalog,MeasureLookup lookup,ProviderOfferUseCases offers,TerritoryUseCases territories){
        this.catalog=catalog;this.lookup=lookup;this.offers=offers;this.territories=territories;
    }
    @GetMapping
    public String list(@RequestParam(value="tab", defaultValue="catalog") String tab,Model model,Principal principal){
        model.addAttribute("offersPage", "offers".equals(tab));
        var own=offers.listMine();var measures=catalog.listActiveMeasures();
        var names=new HashMap<UUID,String>();own.forEach(o->lookup.findById(o.measureId()).ifPresent(m->names.put(m.id(),m.name())));
        var offeredIds=own.stream().map(ProviderOfferView::measureId).collect(java.util.stream.Collectors.toSet());
        model.addAttribute("availableMeasures",measures.stream().filter(m->!offeredIds.contains(m.id())).toList());
        model.addAttribute("offers",own);model.addAttribute("measureNames",names);model.addAttribute("measures",measures);
        var territory=territories.getMine().orElse(null);
        model.addAttribute("territory",territory);
        if(territory!=null)model.addAttribute("municipalityLabel",territories.listMunicipalities().stream().filter(m->m.code().equals(territory.municipalityCode())).findFirst().map(m->m.name()).orElse(territory.municipalityCode()));
        account(model,principal);return "opt/measures";
    }
    @GetMapping("/new")
    public String createForm(@RequestParam(name="measureId",required=false) UUID measureId,Model model,Principal principal){
        var empty=OfferForm.empty();
        if(measureId!=null && catalog.listActiveMeasures().stream().anyMatch(m->m.id().equals(measureId)))
            empty=new OfferForm(measureId.toString(),empty.version(),empty.inPerson(),empty.remote(),empty.venue(),empty.weeks(),empty.exceptions());
        return form(model,principal,null,empty,null);
    }
    @GetMapping("/{id}")
    public String editForm(@PathVariable UUID id,Model model,Principal principal){
        var o=offers.getOffer(id);
        return form(model,principal,o,OfferForm.from(o),null);
    }
    @PostMapping("/new")
    public String create(@RequestParam MultiValueMap<String,String> params,Model model,Principal principal,RedirectAttributes flash){
        return save(null,params,model,principal,flash);
    }
    @PostMapping("/{id}")
    public String update(@PathVariable UUID id,@RequestParam MultiValueMap<String,String> params,Model model,Principal principal,RedirectAttributes flash){
        return save(offers.getOffer(id),params,model,principal,flash);
    }
    private String save(ProviderOfferView current,MultiValueMap<String,String> params,Model model,Principal principal,RedirectAttributes flash){
        var data=OfferForm.parse(params);
        try {
            var command=data.command();
            if(current==null)offers.submitOffer(command);
            else offers.updateMine(current.id(),Long.parseLong(data.version()),command);
            flash.addFlashAttribute("workflowSuccess","Offerta salvata. Verifica lo stato di approvazione del Banco.");
            return "redirect:/opt/measures?tab=offers";
        } catch(IllegalArgumentException|DateTimeException ex){return form(model,principal,current,data,"Dati non validi: controlla misura, modalità e intervalli.");}
          catch(IllegalStateException ex){return form(model,principal,current,data,"Offerta non salvata. Verifica lo stato e ricarica la pagina prima di riprovare.");}
    }
    @PostMapping("/{id}/suspend")
    public String suspend(@PathVariable UUID id,@RequestParam long version,@RequestParam(defaultValue="false") boolean confirmed,RedirectAttributes flash){
        try{if(!confirmed)throw new IllegalArgumentException();offers.suspendMine(id,version);flash.addFlashAttribute("workflowSuccess","Offerta sospesa.");}
        catch(IllegalArgumentException|IllegalStateException ex){flash.addFlashAttribute("workflowError","Sospensione non riuscita. Controlla la conferma e lo stato dell'offerta.");}
        return "redirect:/opt/measures?tab=offers";
    }
    private String form(Model model,Principal principal,ProviderOfferView current,OfferForm data,String error){
        model.addAttribute("offer",current);model.addAttribute("formData",data);model.addAttribute("measures",catalog.listActiveMeasures());
        model.addAttribute("measureName",current==null?"":lookup.findById(current.measureId()).map(MeasureView::name).orElse(current.measureId().toString()));
        model.addAttribute("days",DayOfWeek.values());model.addAttribute("history",current==null?List.of():offers.getHistory(current.id()));
        model.addAttribute("workflowError",error);account(model,principal);return "opt/measure-form";
    }
    @ExceptionHandler(ProviderOfferNotFoundException.class) @ResponseStatus(HttpStatus.NOT_FOUND) public void missing(){}
    private static void account(Model model,Principal p){model.addAttribute("accountName",p==null?"OPT":p.getName());}
    public record WeekRow(String day,String start,String end){}
    public record ExceptionRow(String from,String to){}
    public record OfferForm(String measureId,String version,boolean inPerson,boolean remote,String venue,List<WeekRow> weeks,List<ExceptionRow> exceptions){
        static OfferForm empty(){return new OfferForm("","",false,false,"",List.of(new WeekRow("","","")),List.of(new ExceptionRow("","")));}
        static OfferForm from(ProviderOfferView v){return new OfferForm(v.measureId().toString(),Long.toString(v.version()),v.modes().contains(DeliveryMode.IN_PERSON),v.modes().contains(DeliveryMode.REMOTE),v.venue().orElse(""),
            v.availability().stream().map(w->new WeekRow(w.day().name(),w.start().toString(),w.end().toString())).toList(),v.unavailability().stream().map(x->new ExceptionRow(x.from().toString(),x.to().toString())).toList());}
        static OfferForm parse(MultiValueMap<String,String> p){
            List<String> days=p.getOrDefault("day",List.of()), starts=p.getOrDefault("start",List.of()), ends=p.getOrDefault("end",List.of());
            List<String> from=p.getOrDefault("from",List.of()), to=p.getOrDefault("to",List.of());
            List<WeekRow> weeks=new ArrayList<>();List<ExceptionRow> exceptions=new ArrayList<>();
            for(int i=0;i<Math.max(days.size(),Math.max(starts.size(),ends.size()));i++)weeks.add(new WeekRow(at(days,i),at(starts,i),at(ends,i)));
            for(int i=0;i<Math.max(from.size(),to.size());i++)exceptions.add(new ExceptionRow(at(from,i),at(to,i)));
            return new OfferForm(value(p,"measureId"),value(p,"version"),p.containsKey("inPerson"),p.containsKey("remote"),value(p,"venue"),weeks,exceptions);
        }
        private static String value(MultiValueMap<String,String> p,String key){return Objects.toString(p.getFirst(key),"");}
        private static String at(List<String> l,int i){return i<l.size()?l.get(i):"";}
        ProviderOfferCommand command(){
            var modes=EnumSet.noneOf(DeliveryMode.class);if(inPerson)modes.add(DeliveryMode.IN_PERSON);if(remote)modes.add(DeliveryMode.REMOTE);
            var weekly=weeks.stream().filter(w->!w.day().isBlank()||!w.start().isBlank()||!w.end().isBlank()).map(w->new WeeklyAvailability(DayOfWeek.valueOf(w.day()),LocalTime.parse(w.start()),LocalTime.parse(w.end()))).toList();
            var unavailable=exceptions.stream().filter(x->!x.from().isBlank()||!x.to().isBlank()).map(x->new UnavailabilityPeriod(LocalDateTime.parse(x.from()),LocalDateTime.parse(x.to()))).toList();
            return new ProviderOfferCommand(UUID.fromString(measureId),modes,venue,weekly,unavailable);
        }
    }
}
