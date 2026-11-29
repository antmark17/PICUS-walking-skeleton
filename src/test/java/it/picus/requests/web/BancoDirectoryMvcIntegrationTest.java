package it.picus.requests.web;

import it.picus.organizations.api.DemoOrganizationIds;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "PICUS_DEMO_PASSWORD=password-sintetica-directory-mvc",
        "spring.datasource.url=jdbc:h2:mem:g3-directory-mvc;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@ActiveProfiles("integrated-demo")
@AutoConfigureMockMvc
class BancoDirectoryMvcIntegrationTest {
    private static final String PATH="/banco/organizations";
    @Autowired MockMvc mvc;

    @Test void listsOrganizationsWithoutActivityAndManagesRealTerritory() throws Exception {
        var banco=login("banco");
        var opt=login("opt_a");
        var before=directory(banco);
        assertTrue(before.stream().anyMatch(o->o.id().equals(DemoOrganizationIds.OPT_A)));
        assertTrue(before.stream().anyMatch(o->o.id().equals(DemoOrganizationIds.OPT_B)));
        var a=before.stream().filter(o->o.id().equals(DemoOrganizationIds.OPT_A)).findFirst().orElseThrow();
        mvc.perform(get(PATH).session(opt)).andExpect(status().isForbidden());
        mvc.perform(post(PATH+"/municipalities").session(banco)).andExpect(status().isForbidden());
        mvc.perform(post(PATH+"/municipalities").session(opt).with(csrf()).param("code","G3-TEST").param("name","Comune sintetico")).andExpect(status().isForbidden());
        mvc.perform(post(PATH+"/municipalities").session(banco).with(csrf()).param("code","G3-TEST").param("name","Comune sintetico"))
                .andExpect(redirectedUrl(PATH)).andExpect(flash().attributeExists("workflowSuccess"));
        String assignment=PATH+"/"+a.id()+"/territory";
        String version=a.version()==null?"":a.version().toString();
        mvc.perform(post(assignment).session(banco).with(csrf()).param("version",version).param("municipalityCode","G3-TEST"))
                .andExpect(redirectedUrl(PATH)).andExpect(flash().attributeExists("workflowSuccess"));
        var after=directory(banco).stream().filter(o->o.id().equals(a.id())).findFirst().orElseThrow();
        assertEquals("G3-TEST",after.municipalityCode());
        assertNotNull(after.version());
        mvc.perform(post(assignment).session(banco).with(csrf()).param("version",version).param("municipalityCode","DEMO-CENTRE"))
                .andExpect(redirectedUrl(PATH)).andExpect(flash().attributeExists("workflowError"));
        mvc.perform(post(PATH+"/borders").session(banco).with(csrf()).param("firstCode","G3-TEST").param("secondCode","DEMO-CENTRE").param("adjoining","true"))
                .andExpect(flash().attributeExists("workflowError"));
        mvc.perform(post(PATH+"/borders").session(banco).with(csrf()).param("firstCode","G3-TEST").param("secondCode","DEMO-CENTRE").param("adjoining","true").param("confirmed","true"))
                .andExpect(redirectedUrl(PATH)).andExpect(flash().attributeExists("workflowSuccess"));
        mvc.perform(get(PATH).session(banco)).andExpect(status().isOk()).andExpect(content().string(containsString("Comune sintetico")));
    }

    @SuppressWarnings("unchecked")
    private List<BancoCatalogController.OrgRow> directory(MockHttpSession session) throws Exception {
        return (List<BancoCatalogController.OrgRow>) mvc.perform(get(PATH).session(session)).andExpect(status().isOk())
                .andReturn().getModelAndView().getModel().get("organizations");
    }
    private MockHttpSession login(String username) throws Exception {
        return (MockHttpSession) mvc.perform(formLogin().user(username).password("password-sintetica-directory-mvc"))
                .andExpect(status().is3xxRedirection()).andReturn().getRequest().getSession(false);
    }
}
