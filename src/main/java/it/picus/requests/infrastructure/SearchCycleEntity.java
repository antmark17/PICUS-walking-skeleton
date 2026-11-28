package it.picus.requests.infrastructure;

import it.picus.requests.domain.SearchCycle;
import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "request_search_cycles")
public class SearchCycleEntity {
    @Id @Column(name = "request_id") private UUID requestId;
    @Column(name = "cycle_number", nullable = false) private long cycleNumber;
    @Version private Long version;
    protected SearchCycleEntity() {}
    SearchCycleEntity(SearchCycle cycle) { requestId = cycle.requestId(); cycleNumber = cycle.number(); version = cycle.version(); }
    SearchCycle toDomain() { return new SearchCycle(requestId, cycleNumber, version); }
}
