package it.picus.geocoding.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;

@Entity
@Table(name = "geocode_budget")
class GeocodeBudgetEntity {
    @Id @Column(name = "usage_day", nullable = false) LocalDate day;
    @Column(name = "calls_used", nullable = false) int used;
}
