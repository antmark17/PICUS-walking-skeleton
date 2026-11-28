package it.picus.catalog.infrastructure;

import it.picus.catalog.domain.Measure;
import it.picus.catalog.domain.MeasureRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
public class JpaMeasureRepositoryAdapter implements MeasureRepository {
    private final SpringDataMeasureRepository repository;

    public JpaMeasureRepositoryAdapter(SpringDataMeasureRepository repository) {
        this.repository = repository;
    }

    @Override public Measure save(Measure measure) {
        return repository.saveAndFlush(MeasureEntity.from(measure)).toDomain();
    }

    @Override public Optional<Measure> findById(UUID id) {
        return repository.findById(id).map(MeasureEntity::toDomain);
    }

    @Override public Optional<Measure> findByNameKey(String nameKey) {
        return repository.findByNameKey(nameKey).map(MeasureEntity::toDomain);
    }

    @Override public List<Measure> findAll() {
        return repository.findAllByOrderByNameKeyAscIdAsc().stream().map(MeasureEntity::toDomain).toList();
    }

    @Override public List<Measure> findActive() {
        return repository.findByActiveTrueOrderByNameKeyAscIdAsc().stream().map(MeasureEntity::toDomain).toList();
    }
}
