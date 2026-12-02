package it.picus.catalog.application;

import it.picus.catalog.domain.Measure;
import it.picus.catalog.domain.MeasureRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Dati dimostrativi persistenti: un riavvio non sovrascrive le decisioni del Banco. */
@Component
@ConditionalOnProperty(name = "picus.catalog.demo-enabled", havingValue = "true")
public class DemoCatalogSeed implements ApplicationRunner {
    public static final UUID PSYCHOLOGICAL_SUPPORT = UUID.fromString("77000000-0000-4000-8000-000000000001");
    public static final UUID SCHOOL_SUPPORT = UUID.fromString("77000000-0000-4000-8000-000000000002");
    public static final UUID SERVICE_GUIDANCE = UUID.fromString("77000000-0000-4000-8000-000000000003");

    private final MeasureRepository repository;

    public DemoCatalogSeed(MeasureRepository repository) {
        this.repository = repository;
    }

    @Override @Transactional
    public void run(ApplicationArguments arguments) {
        List<Measure> demo = List.of(
                new Measure(PSYCHOLOGICAL_SUPPORT, "Sostegno psicologico",
                        "Esempio dimostrativo di colloqui di sostegno psicologico; modalita da convalidare.", true, true, null),
                new Measure(SCHOOL_SUPPORT, "Sostegno scolastico",
                        "Esempio dimostrativo di supporto allo studio in presenza.", true, false, null),
                new Measure(SERVICE_GUIDANCE, "Orientamento ai servizi",
                        "Esempio dimostrativo di orientamento ai servizi territoriali, anche da remoto.", true, true, null));
        for (Measure measure : demo) {
            if (repository.findById(measure.id()).isEmpty()) repository.save(measure);
        }
    }
}
