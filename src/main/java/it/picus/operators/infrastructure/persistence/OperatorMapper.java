
package it.picus.operators.infrastructure.persistence;

import it.picus.operators.domain.Operator;

/**
 * Converte il modello di dominio nella rappresentazione
 * persistente e viceversa.
 */
final class OperatorMapper {

    private OperatorMapper() {
    }

    static OperatorEntity toNewEntity(Operator operator) {

        OperatorEntity entity = new OperatorEntity();

        entity.id = operator.id();
        entity.firstName = operator.firstName();
        entity.lastName = operator.lastName();
        entity.type = operator.type();
        entity.email = operator.email();
        entity.phone = operator.phone();
        entity.active = operator.active();
        entity.organizationId = operator.organizationId();
        entity.municipalityCode = operator.municipalityCode();
        entity.measureIds.addAll(operator.measureIds());

        return entity;
    }

    static Operator toDomain(OperatorEntity entity) {

        return new Operator(
                entity.id,
                entity.firstName,
                entity.lastName,
                entity.type,
                entity.email,
                entity.phone,
                entity.active,
                entity.organizationId,
                entity.municipalityCode, entity.measureIds
        );
    }
}
