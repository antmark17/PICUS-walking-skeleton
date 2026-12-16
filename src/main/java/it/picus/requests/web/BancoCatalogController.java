package it.picus.requests.web;

import it.picus.territory.application.IstatMunicipalities;
import it.picus.integration.OrganizationGeography;
import it.picus.catalog.api.*;
import it.picus.providers.api.*;
import it.picus.territory.api.*;
import it.picus.operators.api.OperatorDirectory;
import it.picus.organizations.api.OrganizationLookup;
import it.picus.requests.api.RequestUseCases;
import java.security.Principal;
import java.util.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/banco")
public class BancoCatalogController {
    private final CatalogUseCases catalog;
    private final ProviderOfferUseCases offers;
    private final TerritoryUseCases territories;
    private final TerritoryLookup territoryLookup;
    private final OperatorDirectory operators;
    private final OrganizationLookup organizations;
    private final RequestUseCases requests;
    private final OrganizationGeography geography;
    private final IstatMunicipalities istat;
    public BancoCatalogController(IstatMunicipalities istat,OrganizationGeography geography,CatalogUseCases catalog,ProviderOfferUseCases offers,TerritoryUseCases territories,
            OperatorDirectory operators,OrganizationLookup organizations,RequestUseCases requests,TerritoryLookup territoryLookup) {this.geography=geography;this.istat=istat;
        this.catalog=catalog;this.offers=offers;this.territories=territories;this.territoryLookup=territoryLookup;this.operators=operators;this.organizations=organizations;this.requests=requests;
    }
    @GetMapping("/catalog")
    public String catalog(Model model,Principal principal) {
        // Le misure in uso per prime; quelle disattivate restano in fondo.
        model.addAttribute("measures",catalog.listForBanco().stream().sorted(Comparator.comparing((it.picus.catalog.api.MeasureView m)->!m.active()).thenComparing(it.picus.catalog.api.MeasureView::name,String.CASE_INSENSITIVE_ORDER)).toList()); account(model,principal);return "banco/catalog";
    }
    @GetMapping("/providers")
    public String providers(Model model,Principal principal) {
        var all=offers.listForBanco();var measures=new HashMap<UUID,String>();catalog.listForBanco().forEach(m->measures.put(m.id(),m.name()));
        var orgNames=new HashMap<UUID,String>();all.forEach(o->orgNames.put(o.organizationId(),name(o.organizationId())));
        model.addAttribute("offers",all);model.addAttribute("measureNames",measures);model.addAttribute("orgNames",orgNames);
        var municipalityNames=new HashMap<String,String>();
        territories.listMunicipalities().forEach(m->municipalityNames.put(m.code(),m.name()));
        model.addAttribute("municipalityNames",municipalityNames);
        account(model,principal);return "banco/providers";
    }
    @GetMapping("/organizations")
    public String organizations(Model model,Principal principal) {
        var ids=new TreeSet<UUID>();organizations.listKnown().forEach(o->ids.add(o.id()));offers.listForBanco().forEach(o->ids.add(o.organizationId()));requests.listForBanco().forEach(r->ids.add(r.organizationId()));
        var active=operators.listActive();active.forEach(o->o.organizationId().ifPresent(ids::add));
        var municipalities=territories.listMunicipalities();
        Map<String,String> municipalityNames=new HashMap<>();
        municipalities.forEach(m->municipalityNames.put(m.code(),m.name()));
        var profiles=geography.profiles();
        var rows=ids.stream().filter(organizations::existsById).map(id->{
            var assigned=territories.getForBanco(id);
            String code=assigned.map(OptTerritoryView::municipalityCode).orElse("");
            return new OrgRow(id,name(id),municipalityNames.getOrDefault(code,code.isEmpty()?"Non assegnato":code),code,assigned.map(OptTerritoryView::version).orElse(null),profiles.getOrDefault(id,OrganizationGeography.Profile.EMPTY));
        }).sorted(Comparator.comparing(OrgRow::name).thenComparing(OrgRow::id)).toList();
        model.addAttribute("organizations",rows);
        model.addAttribute("unassigned",rows.stream().filter(r->r.municipalityCode().isEmpty()).count());
        model.addAttribute("provinces",rows.stream().map(r->r.geo().province()).filter(x->!x.isEmpty()).distinct().sorted().toList());
        var counts=new HashMap<String,Long>();
        rows.forEach(r->{if(!r.municipalityCode().isEmpty())counts.merge(territoryLookup.canonicalCode(r.municipalityCode()),1L,Long::sum);});
        var selectable=municipalities.stream().filter(m->territoryLookup.canonicalCode(m.code()).equals(m.code()))
                .sorted(Comparator.comparing(MunicipalityView::name)).toList();
        model.addAttribute("choices",selectable);
        model.addAttribute("canonical",rows.stream().collect(java.util.stream.Collectors.toMap(OrgRow::id,
                r->r.municipalityCode().isEmpty()?"":territoryLookup.canonicalCode(r.municipalityCode()))));
        model.addAttribute("towns",selectable.stream().map(m->{
            var official=istat.byCode(m.code());
            return new TownRow(m.code(),m.name(),official.map(IstatMunicipalities.Entry::provinceCode).orElse(""),
                    territoryLookup.adjacentCodes(m.code()).stream().map(x->municipalityNames.getOrDefault(x,x)).sorted().toList(),
                    counts.getOrDefault(m.code(),0L),official.isPresent());
        }).toList());
        model.addAttribute("operators",active);model.addAttribute("municipalities",municipalities);account(model,principal);return "banco/organizations";
    }
    @PostMapping("/organizations/{id}/territory")
    public String assign(@PathVariable UUID id,@RequestParam(required=false) Long version,@RequestParam String municipalityCode,RedirectAttributes flash) {
        return action("organizations",flash,()->territories.assignOptMunicipality(id,version,municipalityCode));
    }
    private String name(UUID id) {return organizations.lookup(id).map(o->o.name()).orElse(id.toString());}
    private static void account(Model model,Principal principal){model.addAttribute("accountName",principal==null?"Banco":principal.getName());}
    @PostMapping("/catalog/create")
    public String create(@RequestParam String name,@RequestParam String description,@RequestParam(defaultValue="false") boolean remoteAllowed,RedirectAttributes flash) {
        return action("catalog",flash,()->catalog.createMeasure(new MeasureCommand(name,description,remoteAllowed)));
    }
    @PostMapping("/catalog/{id}/edit")
    public String edit(@PathVariable UUID id,@RequestParam long version,@RequestParam String name,@RequestParam String description,@RequestParam(defaultValue="false") boolean remoteAllowed,RedirectAttributes flash) {
        return action("catalog",flash,()->catalog.updateMeasure(id,version,new MeasureCommand(name,description,remoteAllowed)));
    }
    @PostMapping("/catalog/{id}/active")
    public String active(@PathVariable UUID id,@RequestParam long version,@RequestParam boolean active,@RequestParam(defaultValue="false") boolean confirmed,RedirectAttributes flash) {
        return action("catalog",flash,()->{if(!confirmed)throw new IllegalArgumentException("Conferma richiesta");catalog.setMeasureActive(id,version,active);});
    }
    @PostMapping("/providers/{id}/decision")
    public String decision(@PathVariable UUID id,@RequestParam long version,@RequestParam String operation,@RequestParam(required=false) OfferReviewReason reason,RedirectAttributes flash) {
        return action("providers",flash,()->{switch(operation){case "approve"->offers.approve(id,version);case "reject"->offers.reject(id,version,reason);case "suspend"->offers.suspendForBanco(id,version);default->throw new IllegalArgumentException("Azione non valida");}});
    }
    private static String action(String page,RedirectAttributes flash,Runnable work) {
        try {work.run();flash.addFlashAttribute("workflowSuccess","Operazione completata.");}
        catch(IllegalArgumentException ex){flash.addFlashAttribute("workflowError","Dati non validi: controlla i campi.");}
        catch(IllegalStateException ex){flash.addFlashAttribute("workflowError","Operazione non consentita: verifica lo stato aggiornato.");}
        return "redirect:/banco/"+page;
    }
    @ExceptionHandler(ProviderOfferNotFoundException.class)
    @ResponseStatus(org.springframework.http.HttpStatus.NOT_FOUND)
    public void missing() {}
    public record OrgRow(UUID id,String name,String municipality,String municipalityCode,Long version,OrganizationGeography.Profile geo){}
    public record TownRow(String code,String name,String province,List<String> neighbors,long organizations,boolean official){}
}
