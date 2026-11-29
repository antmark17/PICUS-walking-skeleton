
package it.picus.operators.application;

import it.picus.operators.api.DemoOperatorIds;
import it.picus.operators.api.OperatorType;
import it.picus.operators.domain.Operator;
import it.picus.operators.domain.OperatorRepository;
import it.picus.organizations.api.DemoOrganizationIds;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Profile({"demo", "integrated-demo"})
@Order(10)

public class DemoOperatorSeed implements ApplicationRunner {

    private final OperatorRepository operators;

    public DemoOperatorSeed(
            OperatorRepository operators
    ) {
        this.operators = operators;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {

        createIfMissing(
                new Operator(
                        DemoOperatorIds.INTERNAL,
                        "Operatore",
                        "Interno Banco",
                        OperatorType.INTERNO_BANCO,
                        "interno@example.test",
                        null,
                        true,
                        null
                )
        );

        createIfMissing(
                new Operator(
                        DemoOperatorIds.EXTERNAL,
                        "Operatore",
                        "Esterno Banco",
                        OperatorType.ESTERNO_BANCO,
                        "esterno@example.test",
                        null,
                        true,
                        null
                )
        );

        createIfMissing(
                new Operator(
                        DemoOperatorIds.EXTERNAL_OPT,
                        "Operatore",
                        "Esterno OPT A",
                        OperatorType.ESTERNO_OPT,
                        "opt@example.test",
                        null,
                        true,
                        DemoOrganizationIds.OPT_A
                )
        );
    }

    private void createIfMissing(Operator operator) {

        if (operators.findById(operator.id()).isEmpty()) {
            operators.create(operator);
        }
    }
}
