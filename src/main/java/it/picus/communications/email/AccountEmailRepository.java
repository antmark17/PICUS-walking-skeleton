package it.picus.communications.email;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AccountEmailRepository extends JpaRepository<AccountEmailEntity, UUID> {
    Optional<AccountEmailEntity> findByTokenHash(String tokenHash);
}
