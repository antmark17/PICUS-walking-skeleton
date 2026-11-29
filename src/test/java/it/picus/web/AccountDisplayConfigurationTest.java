package it.picus.web;

import it.picus.identity.api.*;
import it.picus.organizations.api.*;
import it.picus.operators.api.*;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class AccountDisplayConfigurationTest {
    @Test void optUsesOrganizationNameNotUsername() {
        var id = UUID.randomUUID();
        CurrentActorProvider actors = () -> new AuthenticatedActor("opt_a", ActorRole.OPT, Optional.of(id));
        var orgs = mock(OrganizationLookup.class);
        when(orgs.lookup(id)).thenReturn(Optional.of(new OrganizationSummary(id,"OPT A")));
        assertEquals("OPT A", AccountDisplayConfiguration.resolve(actors, orgs, null, "opt_a"));
        verify(orgs).lookup(id);
    }
    @Test void bancoUsesAreaName() {
        assertEquals("Banco Alimentare", AccountDisplayConfiguration.resolve(() -> new AuthenticatedActor("banco", ActorRole.BANCO, Optional.empty()), null, null, "banco"));
    }
    @Test void operatorUsesPersonalDirectory() {
        var id = UUID.randomUUID();
        var operators = mock(OperatorDirectory.class);
        when(operators.findById(id)).thenReturn(Optional.of(new OperatorSummary(id,"Nome","Cognome",OperatorType.INTERNO_BANCO,null,null,true,Optional.empty(),true)));
        assertEquals("Nome Cognome",AccountDisplayConfiguration.resolve(() -> new AuthenticatedActor("operatore",ActorRole.OPERATORE,Optional.empty(),Optional.of(id)), null,operators,"operatore"));
    }
    @Test void missingOrganizationFallsBackToAuthenticatedUsername() {
        var id = UUID.randomUUID();
        var orgs = mock(OrganizationLookup.class);
        when(orgs.lookup(id)).thenReturn(Optional.empty());
        assertEquals("opt_a",AccountDisplayConfiguration.resolve(() -> new AuthenticatedActor("opt_a",ActorRole.OPT,Optional.of(id)),orgs,null,"opt_a"));
    }
}
