package it.picus.identity.infrastructure;

import it.picus.identity.infrastructure.persistence.OptAccountService;
import it.picus.organizations.domain.Organization;
import it.picus.organizations.domain.OrganizationRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "PICUS_DEMO_PASSWORD=password-sintetica-session-test"
})
@AutoConfigureMockMvc
class OptSessionValidationIntegrationTest {

    private static final String PASSWORD =
            "password-sintetica-session-test";

    private static final String NEW_PASSWORD =
            "nuova-password-sintetica-session";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private OptAccountService accounts;

    @Autowired
    private OrganizationRepository organizations;

    private UUID organizationId;
    private String username;

    @BeforeEach
    void createOrganizationAndAccount() {

        organizationId = UUID.randomUUID();

        username = "opt_" + organizationId
                .toString()
                .replace("-", "");

        organizations.create(
                new Organization(
                        organizationId,
                        "OPT Session Test"
                )
        );

        accounts.create(
                organizationId,
                username,
                PASSWORD
        );
    }

    @Test
    void validAccountKeepsSessionActive()
            throws Exception {

        MockHttpSession session =
                login(username, PASSWORD);

        mvc.perform(get("/health")
                        .session(session))
                .andExpect(status().isOk())
                .andExpect(authenticated()
                        .withUsername(username));

        assertFalse(session.isInvalid());
    }

    @Test
    void disablingAccountInvalidatesActiveSession()
            throws Exception {

        MockHttpSession session =
                login(username, PASSWORD);

        accounts.disable(organizationId);

        mvc.perform(get("/health")
                        .session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?error"))
                .andExpect(unauthenticated());

        assertTrue(session.isInvalid());

        mvc.perform(formLogin()
                        .user(username)
                        .password(PASSWORD))
                .andExpect(redirectedUrl("/login?error"))
                .andExpect(unauthenticated());

        assertTrue(
                organizations.findById(organizationId)
                        .isPresent()
        );

        assertTrue(
                accounts.findByOrganizationId(organizationId)
                        .isPresent()
        );
    }

    @Test
    void resettingPasswordInvalidatesAllPreviousSessions()
            throws Exception {

        MockHttpSession firstSession =
                login(username, PASSWORD);

        MockHttpSession secondSession =
                login(username, PASSWORD);

        assertNotSame(firstSession, secondSession);

        accounts.resetPassword(
                organizationId,
                NEW_PASSWORD
        );

        mvc.perform(get("/health")
                        .session(firstSession))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?error"))
                .andExpect(unauthenticated());

        mvc.perform(get("/health")
                        .session(secondSession))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?error"))
                .andExpect(unauthenticated());

        assertTrue(firstSession.isInvalid());
        assertTrue(secondSession.isInvalid());

        mvc.perform(formLogin()
                        .user(username)
                        .password(PASSWORD))
                .andExpect(redirectedUrl("/login?error"))
                .andExpect(unauthenticated());

        MockHttpSession newSession =
                login(username, NEW_PASSWORD);

        mvc.perform(get("/health")
                        .session(newSession))
                .andExpect(status().isOk())
                .andExpect(authenticated()
                        .withUsername(username));
    }

    @Test
    void disablingAccountDoesNotAffectOtherOptSessions()
            throws Exception {

        MockHttpSession firstSession =
                login(username, PASSWORD);

        MockHttpSession otherSession =
                login("opt_b", PASSWORD);

        accounts.disable(organizationId);

        mvc.perform(get("/health")
                        .session(firstSession))
                .andExpect(redirectedUrl("/login?error"))
                .andExpect(unauthenticated());

        mvc.perform(get("/health")
                        .session(otherSession))
                .andExpect(status().isOk())
                .andExpect(authenticated()
                        .withUsername("opt_b"));

        assertTrue(firstSession.isInvalid());
        assertFalse(otherSession.isInvalid());
    }

    @Test
    void disablingOptDoesNotAffectBancoSession()
            throws Exception {

        MockHttpSession bancoSession =
                login("banco", PASSWORD);

        accounts.disable(organizationId);

        mvc.perform(get("/health")
                        .session(bancoSession))
                .andExpect(status().isOk())
                .andExpect(authenticated()
                        .withUsername("banco"));

        assertFalse(bancoSession.isInvalid());
    }

    private MockHttpSession login(
            String username,
            String password
    ) throws Exception {

        MvcResult result = mvc.perform(
                        formLogin()
                                .user(username)
                                .password(password)
                )
                .andExpect(status().is3xxRedirection())
                .andExpect(authenticated()
                        .withUsername(username))
                .andReturn();

        MockHttpSession session =
                (MockHttpSession)
                        result.getRequest().getSession(false);

        assertNotNull(session);

        return session;
    }
}