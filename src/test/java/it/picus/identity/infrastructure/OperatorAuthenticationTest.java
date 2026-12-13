
package it.picus.identity.infrastructure;

import it.picus.identity.api.ActorRole;
import it.picus.identity.infrastructure.persistence.OperatorAccountService;
import it.picus.operators.api.OperatorType;
import it.picus.operators.domain.Operator;
import it.picus.operators.domain.OperatorRepository;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:operator-login-tests;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@AutoConfigureMockMvc
class OperatorAuthenticationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private OperatorRepository operators;

    @Autowired
    private OperatorAccountService accounts;

    @Test
    void internalBancoOperatorCanLogin() throws Exception {

        Operator operator = createOperator(
                OperatorType.INTERNO_BANCO,
                true
        );

        String username = newUsername();
        String password = newPassword();

        accounts.create(
                operator.id(),
                username,
                password
        );

        var result = mockMvc.perform(
                        post("/login")
                                .with(csrf())
                                .param("username", username)
                                .param("password", password)
                )
                .andExpect(status().is3xxRedirection())
                .andExpect(
                        redirectedUrl("/operator/dashboard")
                )
                .andExpect(
                        authenticated().withRoles("OPERATORE")
                )
                .andReturn();

        MockHttpSession session =
                (MockHttpSession) result.getRequest()
                        .getSession(false);

        assertNotNull(session);

        SecurityContext context =
                (SecurityContext) session.getAttribute(
                        "SPRING_SECURITY_CONTEXT"
                );

        assertNotNull(context);

        PicusUserPrincipal principal =
                assertInstanceOf(
                        PicusUserPrincipal.class,
                        context.getAuthentication().getPrincipal()
                );

        assertEquals(ActorRole.OPERATORE, principal.role());
        assertEquals(operator.id(), principal.operatorId());
        assertNull(principal.organizationId());
    }

    @Test
    void externalBancoOperatorCanLogin() throws Exception {

        Operator operator = createOperator(
                OperatorType.ESTERNO_BANCO,
                true
        );

        String username = newUsername();
        String password = newPassword();

        accounts.create(
                operator.id(),
                username,
                password
        );

        mockMvc.perform(
                        post("/login")
                                .with(csrf())
                                .param("username", username)
                                .param("password", password)
                )
                .andExpect(status().is3xxRedirection())
                .andExpect(
                        redirectedUrl("/operator/dashboard")
                )
                .andExpect(
                        authenticated().withRoles("OPERATORE")
                );
    }

    @Test
    void inactiveOperatorCannotLogin() throws Exception {

        Operator operator = createOperator(
                OperatorType.INTERNO_BANCO,
                true
        );

        String username = newUsername();
        String password = newPassword();

        accounts.create(
                operator.id(),
                username,
                password
        );

        operators.setActive(
                operator.id(),
                false
        ).orElseThrow();

        mockMvc.perform(
                        post("/login")
                                .with(csrf())
                                .param("username", username)
                                .param("password", password)
                )
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?error"))
                .andExpect(unauthenticated());
    }

    @Test
    void wrongPasswordIsRejected() throws Exception {

        Operator operator = createOperator(
                OperatorType.INTERNO_BANCO,
                true
        );

        String username = newUsername();

        accounts.create(
                operator.id(),
                username,
                newPassword()
        );

        mockMvc.perform(
                        post("/login")
                                .with(csrf())
                                .param("username", username)
                                .param("password", newPassword())
                )
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?error"))
                .andExpect(unauthenticated());
    }

    @Test
    void unknownOperatorAccountIsRejected() throws Exception {

        mockMvc.perform(
                        post("/login")
                                .with(csrf())
                                .param("username", newUsername())
                                .param("password", newPassword())
                )
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?error"))
                .andExpect(unauthenticated());
    }

    @Test
    void operatorCannotAccessBancoOrOptRoutes()
            throws Exception {

        Operator operator = createOperator(
                OperatorType.INTERNO_BANCO,
                true
        );

        String username = newUsername();
        String password = newPassword();

        accounts.create(
                operator.id(),
                username,
                password
        );

        var result = mockMvc.perform(
                        post("/login")
                                .with(csrf())
                                .param("username", username)
                                .param("password", password)
                )
                .andExpect(
                        authenticated().withRoles("OPERATORE")
                )
                .andReturn();

        MockHttpSession session =
                (MockHttpSession) result.getRequest()
                        .getSession(false);

        assertNotNull(session);

        mockMvc.perform(
                        get("/banco/requests")
                                .session(session)
                )
                .andExpect(status().isForbidden());

        mockMvc.perform(
                        get("/opt/requests")
                                .session(session)
                )
                .andExpect(status().isForbidden());
    }
    

    @Test
    void deactivatedOperatorLosesExistingSession()
            throws Exception {

        Operator operator = createOperator(
                OperatorType.INTERNO_BANCO,
                true
        );

        String username = newUsername();
        String password = newPassword();

        accounts.create(
                operator.id(),
                username,
                password
        );

        var result = mockMvc.perform(
                        post("/login")
                                .with(csrf())
                                .param("username", username)
                                .param("password", password)
                )
                .andExpect(
                        authenticated().withRoles("OPERATORE")
                )
                .andReturn();

        MockHttpSession session =
                (MockHttpSession) result.getRequest()
                        .getSession(false);

        assertNotNull(session);
        assertFalse(session.isInvalid());

        // Disattivazione mentre l'operatore e' autenticato.
        operators.setActive(operator.id(), false)
                .orElseThrow();

        mockMvc.perform(
                        get("/operator/dashboard")
                                .session(session)
                )
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?error"))
                .andExpect(unauthenticated());

        assertTrue(session.isInvalid());
    }


    @Test
    void bancoCannotAccessOperatorRoutes()
            throws Exception {

        mockMvc.perform(
                        get("/operator/dashboard")
                                .with(user("banco")
                                        .roles("BANCO"))
                )
                .andExpect(status().isForbidden());
    }

    @Test
    void optCannotAccessOperatorRoutes()
            throws Exception {

        mockMvc.perform(
                        get("/operator/dashboard")
                                .with(user("opt_a")
                                        .roles("OPT"))
                )
                .andExpect(status().isForbidden());
    }

    @Test
    void anonymousUserCannotAccessOperatorRoutes()
            throws Exception {

        mockMvc.perform(
                        get("/operator/dashboard")
                )
                .andExpect(status().is3xxRedirection())
                .andExpect(
                        redirectedUrl("http://localhost/login")
                );
    }

    @Test
    void operatorLoginWithoutCsrfIsRejected()
            throws Exception {

        Operator operator = createOperator(
                OperatorType.INTERNO_BANCO,
                true
        );

        String username = newUsername();
        String password = newPassword();

        accounts.create(
                operator.id(),
                username,
                password
        );

        mockMvc.perform(
                        post("/login")
                                .param("username", username)
                                .param("password", password)
                )
                .andExpect(status().isForbidden())
                .andExpect(unauthenticated());
    }






    @Test
    void revokedAccountLosesExistingSessionAndCannotLogin() throws Exception {
        Operator op = createOperator(OperatorType.INTERNO_BANCO, true);
        String username = newUsername();
        String password = newPassword();
        accounts.create(op.id(), username, password);
        MockHttpSession session = loginSession(username, password);
        accounts.disable(op.id());
        mockMvc.perform(get("/health").session(session))
                .andExpect(redirectedUrl("/login?error")).andExpect(unauthenticated());
        assertTrue(session.isInvalid());
        mockMvc.perform(post("/login").with(csrf()).param("username", username).param("password", password))
                .andExpect(redirectedUrl("/login?error")).andExpect(unauthenticated());
        assertTrue(operators.findById(op.id()).orElseThrow().active());
    }

    @Test
    void passwordResetInvalidatesPreviousSessionsAndAllowsNewLogin() throws Exception {
        Operator op = createOperator(OperatorType.ESTERNO_BANCO, true);
        String username = newUsername();
        String password = newPassword();
        String replacement = newPassword();
        accounts.create(op.id(), username, password);
        MockHttpSession first = loginSession(username, password);
        MockHttpSession second = loginSession(username, password);
        mockMvc.perform(get("/health").session(first)).andExpect(status().isOk());
        accounts.resetPassword(op.id(), replacement);
        mockMvc.perform(get("/health").session(first))
                .andExpect(redirectedUrl("/login?error")).andExpect(unauthenticated());
        mockMvc.perform(get("/health").session(second))
                .andExpect(redirectedUrl("/login?error")).andExpect(unauthenticated());
        assertTrue(first.isInvalid());
        assertTrue(second.isInvalid());
        mockMvc.perform(post("/login").with(csrf()).param("username", username).param("password", password))
                .andExpect(redirectedUrl("/login?error")).andExpect(unauthenticated());
        mockMvc.perform(get("/health").session(loginSession(username, replacement)))
                .andExpect(status().isOk()).andExpect(authenticated().withUsername(username));
    }

    private MockHttpSession loginSession(String username, String password) throws Exception {
        var result = mockMvc.perform(post("/login").with(csrf())
                        .param("username", username).param("password", password))
                .andExpect(authenticated().withUsername(username)).andReturn();
        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        assertNotNull(session);
        return session;
    }

    private Operator createOperator(
            OperatorType type,
            boolean active
    ) {

        return operators.create(
                new Operator(
                        UUID.randomUUID(),
                        "Operatore",
                        "Test",
                        type,
                        null,
                        null,
                        active,
                        null
                )
        );
    }

    private String newUsername() {

        return "operator_"
                + UUID.randomUUID()
                        .toString()
                        .replace("-", "");
    }

    private String newPassword() {

        return UUID.randomUUID().toString();
    }
}
