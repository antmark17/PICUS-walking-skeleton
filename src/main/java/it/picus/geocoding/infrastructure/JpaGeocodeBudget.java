package it.picus.geocoding.infrastructure;

import it.picus.geocoding.application.GeocodeBudget;
import java.time.LocalDate;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class JpaGeocodeBudget implements GeocodeBudget {

    private final SpringDataGeocodeBudgetRepository repository;

    public JpaGeocodeBudget(SpringDataGeocodeBudgetRepository repository) { this.repository = repository; }

    @Override
    @Transactional
    public boolean tryConsume(LocalDate day, int limit) {
        if (limit <= 0) return false;
        if (repository.increment(day, limit) == 1) return true;
        if (repository.existsById(day)) return false;            // row present: the day's budget is spent
        try {
            GeocodeBudgetEntity e = new GeocodeBudgetEntity();
            e.day = day;
            e.used = 1;
            repository.saveAndFlush(e);
            return true;
        } catch (DataIntegrityViolationException concurrent) {
            return repository.increment(day, limit) == 1;
        }
    }

    @Override
    @Transactional(readOnly = true)
    public int used(LocalDate day) { return repository.findById(day).map(e -> e.used).orElse(0); }
}
