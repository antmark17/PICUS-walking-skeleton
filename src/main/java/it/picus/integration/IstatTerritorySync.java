package it.picus.integration;

import it.picus.territory.application.IstatMunicipalities;
import it.picus.territory.domain.Municipality;
import it.picus.territory.domain.TerritoryRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Keeps the territory registry equal to the official geography: all ISTAT municipalities of Campania and their real
 * boundaries. Idempotent. Only borders between two ISTAT codes are reconciled; every other row is left as it is.
 */
@Component
public class IstatTerritorySync {
    private static final Logger LOG = LoggerFactory.getLogger(IstatTerritorySync.class);

    public record Outcome(int municipalitiesAdded, int bordersAdded, int bordersRemoved) {}

    private final TerritoryRepository territories;
    private final IstatMunicipalities istat;
    private final boolean enabled;

    public IstatTerritorySync(TerritoryRepository territories, IstatMunicipalities istat,
            @Value("${picus.territory.istat-sync:true}") boolean enabled) {
        this.territories = territories; this.istat = istat; this.enabled = enabled;
    }

    @Order(1)
    @Transactional
    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        if (!enabled) return;
        Outcome o = synchronize();
        LOG.info("Territorio ISTAT: {} comuni aggiunti, {} confini aggiunti, {} confini errati rimossi",
                o.municipalitiesAdded(), o.bordersAdded(), o.bordersRemoved());
    }

    @Transactional
    public Outcome synchronize() {
        int municipalities = 0, added = 0, removed = 0;
        for (var entry : istat.all()) {
            if (territories.findMunicipality(entry.code()).isEmpty()) {
                territories.addMunicipality(new Municipality(entry.code(), entry.name()));
                municipalities++;
            }
        }
        for (var entry : istat.all()) {
            String code = entry.code();
            var official = istat.neighbors(code);
            var stored = territories.adjacentCodes(code);
            for (String other : official) {
                if (code.compareTo(other) < 0 && !stored.contains(other)) { territories.setBorder(code, other, true); added++; }
            }
            for (String other : stored) {
                if (code.compareTo(other) < 0 && istat.byCode(other).isPresent() && !official.contains(other)) {
                    territories.setBorder(code, other, false);
                    removed++;
                }
            }
        }
        return new Outcome(municipalities, added, removed);
    }
}
