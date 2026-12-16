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

/**
 * Catalogo iniziale ufficiale V34.
 *
 * <p>Il seed e idempotente: inserisce soltanto le misure mancanti e non
 * sovrascrive le successive decisioni del Banco.</p>
 */
@Component
@ConditionalOnProperty(name = "picus.catalog.demo-enabled", havingValue = "true")
public class DemoCatalogSeed implements ApplicationRunner {
    public static final UUID PSYCHOLOGICAL_SUPPORT = UUID.fromString("77000000-0000-4000-8000-000000000001");
    public static final UUID SCHOOL_SUPPORT = UUID.fromString("77000000-0000-4000-8000-000000000002");
    public static final UUID SERVICE_GUIDANCE = UUID.fromString("77000000-0000-4000-8000-000000000003");
    public static final UUID WELCOME_AND_LISTENING = UUID.fromString("77000000-0000-4000-8000-000000000004");
    public static final UUID SERVICE_ACCOMPANIMENT = UUID.fromString("77000000-0000-4000-8000-000000000005");
    public static final UUID FOOD_EDUCATION = UUID.fromString("77000000-0000-4000-8000-000000000006");
    public static final UUID FAMILY_BUDGET = UUID.fromString("77000000-0000-4000-8000-000000000007");
    public static final UUID ADULT_EDUCATION = UUID.fromString("77000000-0000-4000-8000-000000000008");
    public static final UUID JOB_SEARCH = UUID.fromString("77000000-0000-4000-8000-000000000009");
    public static final UUID FIRST_MEDICAL_ASSISTANCE = UUID.fromString("77000000-0000-4000-8000-000000000010");
    public static final UUID LEGAL_PROTECTION = UUID.fromString("77000000-0000-4000-8000-000000000011");
    public static final UUID OTHER = UUID.fromString("77000000-0000-4000-8000-000000000012");

    public static final List<UUID> EXCLUDED_FROM_ACADEMIC = List.of(
            OTHER, FOOD_EDUCATION, SERVICE_ACCOMPANIMENT, SERVICE_GUIDANCE, FAMILY_BUDGET);

    private final MeasureRepository repository;

    public DemoCatalogSeed(MeasureRepository repository) {
        this.repository = repository;
    }

    @Override @Transactional
    public void run(ApplicationArguments arguments) {
        List<Measure> officialCatalog = List.of(
                new Measure(PSYCHOLOGICAL_SUPPORT, "Sostegno psicologico",
                        "Colloqui e interventi di sostegno psicologico.", true, true, null),
                new Measure(SCHOOL_SUPPORT, "Sostegno scolastico",
                        "Supporto allo studio e al percorso scolastico.", true, false, null),
                new Measure(SERVICE_GUIDANCE, "Informazione, consulenza e orientamento",
                        "Informazione, consulenza e orientamento rispetto ai servizi disponibili.", true, true, null),
                new Measure(WELCOME_AND_LISTENING, "Accoglienza e ascolto",
                        "Accoglienza della persona e ascolto del bisogno.", true, false, null),
                new Measure(SERVICE_ACCOMPANIMENT, "Accompagnamento ai servizi",
                        "Accompagnamento della persona ai servizi pubblici o privati.", true, false, null),
                new Measure(FOOD_EDUCATION, "Educativa alimentare",
                        "Educazione a scelte e abitudini alimentari consapevoli.", true, false, null),
                new Measure(FAMILY_BUDGET, "Gestione del bilancio familiare",
                        "Supporto nella pianificazione e gestione del bilancio familiare.", true, false, null),
                new Measure(ADULT_EDUCATION, "Sostegno educativo agli adulti",
                        "Interventi di sostegno educativo rivolti agli adulti.", true, false, null),
                new Measure(JOB_SEARCH, "Orientamento alla ricerca di lavoro",
                        "Orientamento e supporto nella ricerca di opportunità di lavoro.", true, false, null),
                new Measure(FIRST_MEDICAL_ASSISTANCE, "Prima assistenza medica",
                        "Prima assistenza e orientamento verso i servizi sanitari.", true, false, null),
                new Measure(LEGAL_PROTECTION, "Tutela legale",
                        "Informazione e primo orientamento per la tutela legale.", true, false, null),
                new Measure(OTHER, "Altro",
                        "Ulteriori misure approvate e configurate dal Banco.", true, false, null));
        for (Measure measure : officialCatalog) {
            if (repository.findById(measure.id()).isEmpty()
                    && repository.findByNameKey(measure.nameKey()).isEmpty()) {
                repository.save(measure);
            }
        }
        // Aggiorna esclusivamente il valore dimostrativo V34 riconoscibile;
        // eventuali personalizzazioni del Banco restano intatte.
        repository.findById(SERVICE_GUIDANCE)
                .filter(existing -> repository.findByNameKey(
                                "informazione, consulenza e orientamento").isEmpty()
                        && existing.name().equals("Orientamento ai servizi")
                        && existing.description().equals(
                                "Esempio dimostrativo di orientamento ai servizi territoriali, anche da remoto."))
                .ifPresent(existing -> repository.save(existing.withDetails(
                        "Informazione, consulenza e orientamento",
                        "Informazione, consulenza e orientamento rispetto ai servizi disponibili.",
                        existing.remoteAllowed())));
    }
}
