
package it.picus.operators.infrastructure.persistence;

import it.picus.operators.api.OperatorType;
import it.picus.operators.domain.Operator;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.OptimisticLockException;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
class OperatorOptimisticLockTest {

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void rejectsConcurrentUpdateWithStaleVersion() {

        UUID operatorId = UUID.randomUUID();

        Operator operator = new Operator(
                operatorId,
                "Operatore",
                "Test",
                OperatorType.INTERNO_BANCO,
                null,
                null,
                true,
                null
        );

        try (EntityManager setup =
                     entityManagerFactory.createEntityManager()) {

            setup.getTransaction().begin();

            setup.persist(
                    OperatorMapper.toNewEntity(operator)
            );

            setup.getTransaction().commit();
        }

        try (EntityManager first =
                     entityManagerFactory.createEntityManager();

             EntityManager second =
                     entityManagerFactory.createEntityManager()) {

            first.getTransaction().begin();
            second.getTransaction().begin();

            try {

                OperatorEntity firstCopy =
                        first.find(
                                OperatorEntity.class,
                                operatorId
                        );

                OperatorEntity secondCopy =
                        second.find(
                                OperatorEntity.class,
                                operatorId
                        );

                assertEquals(
                        firstCopy.version,
                        secondCopy.version
                );

                firstCopy.active = false;

                first.getTransaction().commit();

                secondCopy.firstName = "Modificato";

                assertThrows(
                        OptimisticLockException.class,
                        second::flush
                );

            } finally {

                if (first.getTransaction().isActive()) {
                    first.getTransaction().rollback();
                }

                if (second.getTransaction().isActive()) {
                    second.getTransaction().rollback();
                }
            }

        } finally {

            try (EntityManager verification =
                         entityManagerFactory.createEntityManager()) {

                verification.getTransaction().begin();

                OperatorEntity stored =
                        verification.find(
                                OperatorEntity.class,
                                operatorId
                        );

                try {

                    assertNotNull(stored);
                    assertFalse(stored.active);
                    assertEquals("Operatore", stored.firstName);

                } finally {

                    if (stored != null) {
                        verification.remove(stored);
                    }

                    verification.getTransaction().commit();
                }
            }
        }
    }
}
