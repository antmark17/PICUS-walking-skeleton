package it.picus.territory.application;

import it.picus.territory.domain.TerritoryRepository;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * The demo and hand-registered codes stay in historical records; for territorial reasoning they are the same place as
 * the official ISTAT municipality, once that one is registered. Nothing is rewritten.
 */
@Component
public class MunicipalityAliases {
    private static final Map<String, String> DEMO = Map.of("DEMO-CENTRE", "Vico Equense", "DEMO-NEIGHBOR", "Castellammare di Stabia",
            "DEMO-OUTSIDE", "Gragnano", "DEMO-D", "Pompei", "DEMO-E", "Scafati", "DEMO-F", "Angri");

    private final TerritoryRepository repository;
    private final IstatMunicipalities istat;

    public MunicipalityAliases(TerritoryRepository repository, IstatMunicipalities istat) {
        this.repository = repository; this.istat = istat;
    }

    public String canonical(String code) {
        if (code == null || istat.byCode(code).isPresent()) return code;
        String name = DEMO.containsKey(code) ? DEMO.get(code)
                : repository.findMunicipality(code).map(m -> m.name()).orElse(null);
        return istat.resolve(name, null).map(IstatMunicipalities.Entry::code)
                .filter(official -> repository.findMunicipality(official).isPresent()).orElse(code);
    }
}
