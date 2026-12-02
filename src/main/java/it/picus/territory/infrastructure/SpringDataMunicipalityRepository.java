package it.picus.territory.infrastructure;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SpringDataMunicipalityRepository extends JpaRepository<MunicipalityEntity, String> {
    List<MunicipalityEntity> findAllByOrderByCodeAsc();
}
