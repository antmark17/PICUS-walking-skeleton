package it.picus.reporting.web;

import it.picus.identity.infrastructure.persistence.OperatorAccountService;
import it.picus.operators.api.OperatorType;
import it.picus.operators.domain.Operator;
import it.picus.operators.domain.OperatorRepository;
import it.picus.reporting.api.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"PICUS_DEMO_PASSWORD=password-sintetica-per-reporting-mvc","spring.datasource.url=jdbc:h2:mem:reporting-mvc;DB_CLOSE_DELAY=-1"})
@AutoConfigureMockMvc
class ReportingMvcFlowTest {
    @Autowired MockMvc mvc;
    @Autowired OperatorRepository operators;
    @Autowired OperatorAccountService accounts;
    @Test void workflowWithPrivateDraftsAndRealDownloads() throws Exception {
        var operator=newOperator();var other=newOperator();var banco=login("banco","password-sintetica-per-reporting-mvc");var opt=login("opt_a","password-sintetica-per-reporting-mvc");
        mvc.perform(get("/operator/reports").session(operator)).andExpect(status().isOk());
        mvc.perform(get("/operator/proposals").session(operator)).andExpect(status().isOk());
        mvc.perform(get("/operator/appointments").session(operator)).andExpect(status().isOk());
        mvc.perform(get("/banco/reports").session(banco)).andExpect(status().isOk());
        mvc.perform(get("/banco/opt-statistics").session(banco)).andExpect(status().isOk());
        mvc.perform(get("/operator/reports").session(opt)).andExpect(status().isForbidden());
        mvc.perform(post("/operator/reports").session(operator).param("year","2026").param("quarter","4")).andExpect(status().isForbidden());
        String url=Objects.requireNonNull(mvc.perform(post("/operator/reports").session(operator).with(csrf()).param("year","2026").param("quarter","4")).andExpect(status().is3xxRedirection()).andReturn().getResponse().getRedirectedUrl());
        assertEquals(url,mvc.perform(post("/operator/reports").session(operator).with(csrf()).param("year","2026").param("quarter","4")).andExpect(status().is3xxRedirection()).andReturn().getResponse().getRedirectedUrl());
        String bancoUrl=url.replace("/operator/","/banco/");
        mvc.perform(get(url).session(other)).andExpect(status().isNotFound());
        mvc.perform(get(bancoUrl).session(banco)).andExpect(status().isNotFound());
        var draft=detail(url,operator);assertEquals(ReportStatus.BOZZA,draft.summary().status());
        mvc.perform(get(url).session(operator)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("3 · Riepilogo e invio")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("form=\"report-save-form\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"report-submit-form\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Nessuna attività registrata")));

        mvc.perform(save(url,operator,draft.summary().version(),"4")).andExpect(status().is3xxRedirection());
        var saved=detail(url,operator);assertEquals(4,saved.statistics().totalDistinctBeneficiaries());assertNull(saved.statistics().minors());
        mvc.perform(post(url+"/submit").session(operator).with(csrf()).param("expectedVersion",saved.summary().version().toString()).param("accuracyConfirmed","true")).andExpect(status().is3xxRedirection());
        var received=detail(bancoUrl,banco);assertEquals(ReportStatus.INVIATA,received.summary().status());
        mvc.perform(post(bancoUrl+"/start-review").session(banco).with(csrf()).param("expectedVersion",received.summary().version().toString())).andExpect(status().is3xxRedirection());
        var review=detail(bancoUrl,banco);assertEquals(ReportStatus.IN_VERIFICA,review.summary().status());
        mvc.perform(post(bancoUrl+"/return").session(banco).with(csrf()).param("expectedVersion",review.summary().version().toString()).param("reason","STATISTICHE_INCOMPLETE")).andExpect(status().is3xxRedirection());
        var correction=detail(url,operator);assertEquals(ReportStatus.DA_CORREGGERE,correction.summary().status());
        mvc.perform(save(url,operator,correction.summary().version(),"6")).andExpect(status().is3xxRedirection());
        assertEquals(4,detail(bancoUrl,banco).statistics().totalDistinctBeneficiaries());
        var corrected=detail(url,operator);mvc.perform(post(url+"/submit").session(operator).with(csrf()).param("expectedVersion",corrected.summary().version().toString()).param("accuracyConfirmed","true")).andExpect(status().is3xxRedirection());
        var second=detail(bancoUrl,banco);assertEquals(6,second.statistics().totalDistinctBeneficiaries());
        mvc.perform(post(bancoUrl+"/start-review").session(banco).with(csrf()).param("expectedVersion",second.summary().version().toString())).andExpect(status().is3xxRedirection());
        var secondReview=detail(bancoUrl,banco);mvc.perform(post(bancoUrl+"/verify").session(banco).with(csrf()).param("expectedVersion",secondReview.summary().version().toString()).param("confirmed","true")).andExpect(status().is3xxRedirection());
        assertEquals(ReportStatus.VERIFICATA,detail(bancoUrl,banco).summary().status());
        mvc.perform(get(bancoUrl+"/revisions").session(banco)).andExpect(status().isOk());
        mvc.perform(get(bancoUrl+"/export").param("format","PDF").session(banco)).andExpect(status().isOk()).andExpect(header().exists("Content-Disposition"));
        mvc.perform(get(url+"/export").param("format","CSV").session(operator)).andExpect(status().isOk()).andExpect(header().exists("Content-Disposition"));
        mvc.perform(get(url+"/export").param("format","CSV").session(other)).andExpect(status().isNotFound());
    }
    @Test void operatorCanSaveManualActivityUsingIntegratedCatalogAndMunicipality() throws Exception {
        var operator=newOperator();
        var day=java.time.LocalDate.now(java.time.ZoneId.of("Europe/Rome"));
        String url=Objects.requireNonNull(mvc.perform(post("/operator/reports").session(operator).with(csrf())
                .param("year",Integer.toString(day.getYear())).param("quarter",Integer.toString((day.getMonthValue()-1)/3+1)))
                .andExpect(status().is3xxRedirection()).andReturn().getResponse().getRedirectedUrl());
        var draft=detail(url,operator);
        var measure=it.picus.catalog.application.DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT;
        mvc.perform(save(url,operator,draft.summary().version(),"4")
                .param("manualId","").param("manualDate",day.toString()).param("manualStart","09:00").param("manualEnd","10:00")
                .param("manualMeasure",measure.toString()).param("manualMunicipality","Comune demo centrale")
                .param("manualMode","IN_PERSON").param("manualOrganization","").param("manualCount","4").param("manualType","INDIVIDUAL"))
                .andExpect(status().is3xxRedirection());
        var activity=detail(url,operator).activities().getFirst();
        assertEquals(measure,activity.measureId());
        assertEquals("Sostegno psicologico",activity.measureDescription());
        assertEquals("Comune demo centrale",activity.municipality());
        mvc.perform(get(url+"/import").session(operator)).andExpect(status().isOk()).andExpect(model().attribute("available",true));
    }
    @Test void sidebarNameRemainsStableAcrossAuthenticatedPages() throws Exception {
        var opt=login("opt_a","password-sintetica-per-reporting-mvc");
        for (String page : List.of("/opt/dashboard", "/opt/requests", "/opt/proposals", "/opt/appointments", "/opt/measures", "/opt/statistics")) {
            mvc.perform(get(page).session(opt)).andExpect(status().isOk())
                    .andExpect(model().attribute("sidebarAccountName", "OPT A"))
                    .andExpect(content().string(org.hamcrest.Matchers.containsString("<strong>OPT A</strong>")));
        }
        var operator=newOperator();
        for (String page : List.of("/operator/dashboard", "/operator/reports", "/operator/proposals", "/operator/appointments", "/operator/profile")) {
            mvc.perform(get(page).session(operator)).andExpect(status().isOk())
                    .andExpect(model().attribute("sidebarAccountName", "Operatore Test"));
        }
    }
    @Test void operatorProfileIsSeparateAndProtected() throws Exception {
        var operator=newOperator();var opt=login("opt_a","password-sintetica-per-reporting-mvc");
        mvc.perform(get("/operator/profile").session(operator)).andExpect(status().isOk())
                .andExpect(view().name("operator/profile"))
                .andExpect(model().attribute("accountName","Operatore Test"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Misure e disponibilità")));
        mvc.perform(get("/operator/dashboard").session(operator)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("/operator/profile")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("id=\"profile\""))));
        mvc.perform(get("/operator/profile").session(opt)).andExpect(status().isForbidden());
        mvc.perform(get("/operator/reports").session(operator)).andExpect(status().isOk())
                .andExpect(model().attribute("year",ReportWebSupport.year()))
                .andExpect(model().attribute("quarter",ReportWebSupport.quarter()));
        mvc.perform(get("/operator/reports").session(operator).param("year", "2025").param("quarter", "2"))
                .andExpect(status().isOk()).andExpect(model().attribute("year",2025)).andExpect(model().attribute("quarter",2));
    }
    @Test void operatorSheetIsStoredReadBackAndShownToTheBanco() throws Exception {
        var operator=newOperator();var banco=login("banco","password-sintetica-per-reporting-mvc");
        String url=Objects.requireNonNull(mvc.perform(post("/operator/reports").session(operator).with(csrf()).param("year","2025").param("quarter","3"))
                .andExpect(status().is3xxRedirection()).andReturn().getResponse().getRedirectedUrl());
        mvc.perform(save(url,operator,detail(url,operator).summary().version(),"10").param("familyUnits","8")
                .param("birthPlace","Salerno").param("birthDate","1985-04-12").param("fiscalCode","rssmra85d12h703x")
                .param("profession","PSICOLOGO").param("contract","PART_TIME_DETERMINATO").param("level","D2")
                .param("hourlyCost","23,50").param("hoursWorked","120").param("publicServiceHouseholds","3")
                .param("privateServiceHouseholds","2")).andExpect(status().is3xxRedirection());
        var sheet=detail(url,operator).statistics().sheet();
        assertNotNull(sheet);assertEquals("Salerno",sheet.birthPlace());assertEquals("RSSMRA85D12H703X",sheet.fiscalCode());
        assertEquals(java.time.LocalDate.of(1985,4,12),sheet.birthDate());assertEquals(OperatorSheet.Level.D2,sheet.level());
        assertEquals(0,new java.math.BigDecimal("23.50").compareTo(sheet.hourlyCost()));
        assertEquals(2,sheet.privateServiceHouseholds());
        var saved=detail(url,operator);
        mvc.perform(post(url+"/submit").session(operator).with(csrf()).param("expectedVersion",saved.summary().version().toString()).param("accuracyConfirmed","true")).andExpect(status().is3xxRedirection());
        mvc.perform(get(url.replace("/operator/","/banco/")).session(banco)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Scheda operatore")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("RSSMRA85D12H703X")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("12/04/1985")));
    }
    private ReportDetailDto detail(String url,MockHttpSession session) throws Exception {return (ReportDetailDto)Objects.requireNonNull(mvc.perform(get(url).session(session)).andExpect(status().isOk()).andReturn().getModelAndView()).getModel().get("report");}
    private MockHttpServletRequestBuilder save(String url,MockHttpSession session,Long version,String total){return post(url+"/save").session(session).with(csrf()).param("expectedVersion",version.toString()).param("totalDistinctBeneficiaries",total).param("withDisability","0").param("thirdCountryNationals","0").param("foreignersAndMinorities","0").param("homeless","0");}
    private MockHttpSession newOperator() throws Exception {UUID id=UUID.randomUUID();String username="operator_"+id.toString().replace("-","");String password=UUID.randomUUID().toString();operators.create(new Operator(id,"Operatore","Test",OperatorType.INTERNO_BANCO,null,null,true,null));accounts.create(id,username,password);return login(username,password);}
    private MockHttpSession login(String username,String password) throws Exception {return (MockHttpSession)Objects.requireNonNull(mvc.perform(formLogin().user(username).password(password)).andExpect(status().is3xxRedirection()).andReturn().getRequest().getSession(false));}
}
