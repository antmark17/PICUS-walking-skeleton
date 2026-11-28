package it.picus.territory.infrastructure;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SpringDataBorderRepository extends JpaRepository<BorderEntity, String> {
    List<BorderEntity> findByFirstCodeOrSecondCode(String firstCode, String secondCode);
}
