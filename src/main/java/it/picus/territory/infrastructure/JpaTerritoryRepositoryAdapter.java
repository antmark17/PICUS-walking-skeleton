package it.picus.territory.infrastructure;

import it.picus.territory.domain.*;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;
import jakarta.persistence.*;

@Repository
@Transactional(readOnly = true)
public class JpaTerritoryRepositoryAdapter implements TerritoryRepository {
    private final SpringDataMunicipalityRepository municipalities;
    private final SpringDataBorderRepository borders;
    private final SpringDataOptTerritoryRepository territories;
    @PersistenceContext private EntityManager entityManager;
    public JpaTerritoryRepositoryAdapter(SpringDataMunicipalityRepository municipalities,
            SpringDataBorderRepository borders, SpringDataOptTerritoryRepository territories) {
        this.municipalities = municipalities; this.borders = borders; this.territories = territories;
    }
    @Override @Transactional public Municipality addMunicipality(Municipality municipality) {
        return municipalities.saveAndFlush(new MunicipalityEntity(municipality)).toDomain();
    }
    @Override public Optional<Municipality> findMunicipality(String code) {
        return municipalities.findById(code).map(MunicipalityEntity::toDomain);
    }
    @Override public List<Municipality> listMunicipalities() {
        return municipalities.findAllByOrderByCodeAsc().stream().map(MunicipalityEntity::toDomain).toList();
    }
    @Override @Transactional public void setBorder(String firstCode, String secondCode, boolean adjoining) {
        String key = BorderEntity.key(firstCode, secondCode);
        if (!adjoining) borders.deleteById(key);
        else if (!borders.existsById(key)) borders.saveAndFlush(new BorderEntity(firstCode, secondCode));
    }
    @Override public Set<String> adjacentCodes(String code) {
        return Set.copyOf(borders.findByFirstCodeOrSecondCode(code, code).stream()
                .map(border -> border.other(code)).collect(Collectors.toSet()));
    }
    @Override @Transactional public OptTerritory saveOptTerritory(OptTerritory territory) {
        return territories.saveAndFlush(new OptTerritoryEntity(territory)).toDomain();
    }
    @Override public Optional<OptTerritory> findOptTerritory(UUID organizationId) {
        return territories.findById(organizationId).map(OptTerritoryEntity::toDomain);
    }
    @Override @Transactional(propagation = Propagation.MANDATORY) public Optional<OptTerritory> findOptTerritoryForUpdate(UUID organizationId) {
        return territories.findLocked(organizationId).map(entity -> { entityManager.refresh(entity, LockModeType.PESSIMISTIC_WRITE); return entity.toDomain(); });
    }
}
