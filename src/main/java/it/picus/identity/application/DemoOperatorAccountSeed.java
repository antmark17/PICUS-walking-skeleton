
package it.picus.identity.application;

import it.picus.identity.infrastructure.persistence.OperatorAccountService;
import it.picus.operators.api.DemoOperatorIds;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Component
@Profile({"demo", "integrated-demo"})
@Order(20)

public class DemoOperatorAccountSeed
        implements ApplicationRunner {

    private final OperatorAccountService accounts;
    private final String demoPassword;

    public DemoOperatorAccountSeed(
            OperatorAccountService accounts,
            @Value("${PICUS_DEMO_PASSWORD:}")
            String demoPassword
    ) {
        this.accounts = accounts;
        this.demoPassword = demoPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {

        createIfMissing(
                DemoOperatorIds.INTERNAL,
                "operator_internal"
        );

        createIfMissing(
                DemoOperatorIds.EXTERNAL,
                "operator_external"
        );
    }

    private void createIfMissing(
            UUID operatorId,
            String username
    ) {

        if (accounts.findByOperatorId(operatorId).isPresent()) {
            return;
        }

        if (demoPassword == null || demoPassword.isBlank()) {

            throw new IllegalStateException(
                    "Configurare PICUS_DEMO_PASSWORD "
                            + "prima di creare gli account demo"
            );
        }

        accounts.create(
                operatorId,
                username,
                demoPassword
        );
    }
}
