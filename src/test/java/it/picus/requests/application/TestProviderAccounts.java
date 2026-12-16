package it.picus.requests.application;

import it.picus.identity.infrastructure.persistence.OperatorAccountService;
import it.picus.identity.infrastructure.persistence.OptAccountService;
import java.util.UUID;

/** Account reali per gli erogatori di test: senza account abilitato un erogatore non e candidabile. */
public final class TestProviderAccounts {
    private static final String PASSWORD = "password-solo-test";

    private TestProviderAccounts() {}

    public static void forOpts(OptAccountService accounts, UUID... organizations) {
        for (UUID id : organizations) {
            if (accounts.findByOrganizationId(id).isEmpty()) accounts.create(id, "opt_t" + hex(id), PASSWORD);
        }
    }

    public static void forOperator(OperatorAccountService accounts, UUID operator) {
        if (accounts.findByOperatorId(operator).isEmpty()) accounts.create(operator, "operator_t" + hex(operator), PASSWORD);
    }

    private static String hex(UUID id) { return id.toString().replace("-", "").substring(12); }
}
