package it.picus.communications.email;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EmailOutboxRepository extends JpaRepository<EmailOutboxEntity, UUID> {
    List<EmailOutboxEntity> findTop50BySentAtIsNullAndAttemptsLessThanAndNextAttemptAtLessThanEqualOrderByCreatedAt(
            int attempts, Instant now);
}
