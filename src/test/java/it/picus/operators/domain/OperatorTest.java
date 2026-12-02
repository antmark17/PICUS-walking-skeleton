
package it.picus.operators.domain;

import it.picus.operators.api.OperatorType;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class OperatorTest {

    private static final UUID OPERATOR_ID = UUID.randomUUID();
    private static final UUID ORGANIZATION_ID = UUID.randomUUID();

    @Test
    void internalBancoOperatorCanLogin() {

        Operator operator = createOperator(
                OperatorType.INTERNO_BANCO,
                true,
                null
        );

        assertTrue(operator.isPersonalAccountEligible());
        assertTrue(operator.canLogin());
        assertNull(operator.organizationId());
    }

    @Test
    void externalBancoOperatorCanLogin() {

        Operator operator = createOperator(
                OperatorType.ESTERNO_BANCO,
                true,
                null
        );

        assertTrue(operator.isPersonalAccountEligible());
        assertTrue(operator.canLogin());
    }

    @Test
    void externalOptOperatorCannotHavePersonalAccount() {

        Operator operator = createOperator(
                OperatorType.ESTERNO_OPT,
                true,
                ORGANIZATION_ID
        );

        assertFalse(operator.isPersonalAccountEligible());
        assertFalse(operator.canLogin());

        assertEquals(
                ORGANIZATION_ID,
                operator.organizationId()
        );
    }

    @Test
    void externalOptOperatorRequiresOrganizationId() {

        assertThrows(IllegalArgumentException.class, () ->
                createOperator(
                        OperatorType.ESTERNO_OPT,
                        true,
                        null
                )
        );
    }

    @Test
    void bancoOperatorsCannotHaveOrganizationId() {

        assertThrows(IllegalArgumentException.class, () ->
                createOperator(
                        OperatorType.INTERNO_BANCO,
                        true,
                        ORGANIZATION_ID
                )
        );

        assertThrows(IllegalArgumentException.class, () ->
                createOperator(
                        OperatorType.ESTERNO_BANCO,
                        true,
                        ORGANIZATION_ID
                )
        );
    }

    @Test
    void inactiveOperatorCannotLogin() {

        Operator activeOperator = createOperator(
                OperatorType.INTERNO_BANCO,
                true,
                null
        );

        Operator inactiveOperator =
                activeOperator.withActive(false);

        assertTrue(activeOperator.active());
        assertFalse(inactiveOperator.active());

        assertTrue(inactiveOperator.isPersonalAccountEligible());
        assertFalse(inactiveOperator.canLogin());

        assertEquals(
                activeOperator.id(),
                inactiveOperator.id()
        );
    }

    @Test
    void operatorRequiresFirstAndLastName() {

        assertThrows(IllegalArgumentException.class, () ->
                new Operator(
                        OPERATOR_ID,
                        " ",
                        "Demo",
                        OperatorType.INTERNO_BANCO,
                        null,
                        null,
                        true,
                        null
                )
        );

        assertThrows(IllegalArgumentException.class, () ->
                new Operator(
                        OPERATOR_ID,
                        "Operatore",
                        "",
                        OperatorType.INTERNO_BANCO,
                        null,
                        null,
                        true,
                        null
                )
        );
    }

    @Test
    void operatorRequiresIdAndType() {

        assertThrows(NullPointerException.class, () ->
                new Operator(
                        null,
                        "Operatore",
                        "Demo",
                        OperatorType.INTERNO_BANCO,
                        null,
                        null,
                        true,
                        null
                )
        );

        assertThrows(NullPointerException.class, () ->
                createOperator(null, true, null)
        );
    }

    private Operator createOperator(
            OperatorType type,
            boolean active,
            UUID organizationId
    ) {

        return new Operator(
                OPERATOR_ID,
                "Operatore",
                "Demo",
                type,
                "operatore@example.test",
                null,
                active,
                organizationId
        );
    }
}
