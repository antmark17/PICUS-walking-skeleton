package it.picus.reporting.web;

import it.picus.reporting.api.*;
import java.time.*;
import java.util.*;
import org.springframework.util.MultiValueMap;

/**
 * Form MVC: solo dati di input, nessuna identita' o regola di dominio
 * duplicata.
 */
public record ReportForm(String expectedVersion, List<ManualRow> manual, List<ImportedRow> imported,
        Counts counts, String note) {
    public record ManualRow(String id, String date, String startTime, String endTime, String measureId,
            String municipality, String mode, String organizationId, String count, String type) {
        ManualActivityInput command() {
            return new ManualActivityInput(uuid(id), LocalDate.parse(date), LocalTime.parse(startTime),
                    LocalTime.parse(endTime),
                    UUID.fromString(measureId), municipality, ActivityMode.valueOf(mode), uuid(organizationId),
                    Integer.parseInt(count), BeneficiaryType.valueOf(type));
        }

        static ManualRow from(ReportActivityDto a) {
            return new ManualRow(str(a.id()), str(a.date()), str(a.startTime()), str(a.endTime()), str(a.measureId()),
                    str(a.municipality()), str(a.mode()), str(a.organizationId()), str(a.beneficiariesCount()),
                    str(a.beneficiaryType()));
        }
    }

    public record ImportedRow(
            String id,
            String count,
            String type,
            String endTime) {

        public ImportedRow(
                String id,
                String count,
                String type) {
            this(id, count, type, "");
        }

        ImportedActivityUpdate command() {

            return new ImportedActivityUpdate(
                    UUID.fromString(id),
                    Integer.parseInt(count),
                    BeneficiaryType.valueOf(type),
                    endTime == null || endTime.isBlank()
                            ? null
                            : LocalTime.parse(endTime));
        }
    }

    public record Counts(String totalDistinctBeneficiaries, String withDisability, String thirdCountryNationals,
            String foreignersAndMinorities, String homeless, String minors, String adults18To64, String seniors65Plus,
            String familyUnits, String women, String men, String adults18To29, String adults30To64, String seniorsOver65,
            SheetFields sheet) {
        public Counts(String totalDistinctBeneficiaries, String withDisability, String thirdCountryNationals,
                String foreignersAndMinorities, String homeless, String minors, String adults18To64, String seniors65Plus,
                String familyUnits, String women, String men, String adults18To29, String adults30To64,
                String seniorsOver65) {
            this(totalDistinctBeneficiaries, withDisability, thirdCountryNationals, foreignersAndMinorities, homeless,
                    minors, adults18To64, seniors65Plus, familyUnits, women, men, adults18To29, adults30To64,
                    seniorsOver65, SheetFields.EMPTY);
        }
        public Counts(String totalDistinctBeneficiaries, String withDisability, String thirdCountryNationals,
                String foreignersAndMinorities, String homeless, String minors, String adults18To64, String seniors65Plus,
                String familyUnits) {
            this(totalDistinctBeneficiaries, withDisability, thirdCountryNationals, foreignersAndMinorities,
                    homeless, minors, adults18To64, seniors65Plus, familyUnits, "", "", "", "", "");
        }
        BeneficiaryStatisticsDto command() {
            return new BeneficiaryStatisticsDto(Integer.parseInt(totalDistinctBeneficiaries),
                    Integer.parseInt(withDisability), Integer.parseInt(thirdCountryNationals),
                    Integer.parseInt(foreignersAndMinorities), Integer.parseInt(homeless), optional(minors),
                    optional(adults18To64), optional(seniors65Plus), optional(familyUnits),
                    optional(women), optional(men), optional(adults18To29), optional(adults30To64), optional(seniorsOver65),
                    sheet.command());
        }

        static Counts from(BeneficiaryStatisticsDto s) {
            return new Counts(str(s.totalDistinctBeneficiaries()), str(s.withDisability()),
                    str(s.thirdCountryNationals()), str(s.foreignersAndMinorities()), str(s.homeless()),
                    str(s.minors()), str(s.adults18To64()), str(s.seniors65Plus()), str(s.familyUnits()),
                    str(s.women()), str(s.men()), str(s.adults18To29()), str(s.adults30To64()), str(s.seniorsOver65()),
                    SheetFields.from(s.sheet()));
        }
    }

    public record SheetFields(String birthPlace, String birthDate, String fiscalCode, String profession,
            String contract, String level, String hourlyCost, String hoursWorked, String publicServiceHouseholds,
            String privateServiceHouseholds) {
        static final SheetFields EMPTY = new SheetFields("", "", "", "", "", "", "", "", "", "");

        OperatorSheet command() {
            return OperatorSheet.of(birthPlace, birthDate.isBlank() ? null : LocalDate.parse(birthDate), fiscalCode,
                    profession.isBlank() ? null : OperatorSheet.Profession.valueOf(profession),
                    contract.isBlank() ? null : OperatorSheet.Contract.valueOf(contract),
                    level.isBlank() ? null : OperatorSheet.Level.valueOf(level), decimal(hourlyCost),
                    decimal(hoursWorked), optional(publicServiceHouseholds), optional(privateServiceHouseholds));
        }

        private static java.math.BigDecimal decimal(String x) {
            return x.isBlank() ? null : new java.math.BigDecimal(x.strip().replace(',', '.'));
        }

        static SheetFields from(OperatorSheet s) {
            return s == null ? EMPTY : new SheetFields(str(s.birthPlace()), str(s.birthDate()), str(s.fiscalCode()),
                    str(s.profession()), str(s.contract()), str(s.level()), str(s.hourlyCost()), str(s.hoursWorked()),
                    str(s.publicServiceHouseholds()), str(s.privateServiceHouseholds()));
        }
    }

    static ReportForm from(ReportDetailDto report) {
        var manual = report.activities().stream().filter(a -> a.origin() == ActivityOrigin.DIRECT).map(ManualRow::from)
                .toList();
        var imported = report.activities().stream().filter(a -> a.origin() == ActivityOrigin.PICUS)
                .map(a -> new ImportedRow(str(a.id()), str(a.beneficiariesCount()), str(a.beneficiaryType()))).toList();
        return new ReportForm(str(report.summary().version()), manual, imported, Counts.from(report.statistics()),
                str(report.note()));
    }

    static ReportForm parse(MultiValueMap<String, String> p) {
        // Le righe ripetibili sono inviate come liste parallele; ogni campo, anche
        // vuoto, e' presente.
        List<ManualRow> manual = new ArrayList<>();
        List<String> ids = p.getOrDefault("manualId", List.of());
        String[] keys = { "manualDate", "manualStart", "manualEnd", "manualMeasure", "manualMunicipality", "manualMode",
                "manualOrganization", "manualCount", "manualType" };
        for (String key : keys)
            if (p.getOrDefault(key, List.of()).size() != ids.size())
                throw new IllegalArgumentException("Registro attivita' incompleto");
        for (int i = 0; i < ids.size(); i++)
            manual.add(new ManualRow(ids.get(i), at(p, keys[0], i), at(p, keys[1], i), at(p, keys[2], i),
                    at(p, keys[3], i), at(p, keys[4], i), at(p, keys[5], i), at(p, keys[6], i), at(p, keys[7], i),
                    at(p, keys[8], i)));
        var imported = new ArrayList<ImportedRow>();

        var importedIds = p.getOrDefault("importedId", List.of());

        var importedEndTimes = p.getOrDefault("importedEndTime", List.of());

        if (p.getOrDefault("importedCount", List.of())
                .size() != importedIds.size()

                || p.getOrDefault("importedType", List.of())
                        .size() != importedIds.size()) {

            throw new IllegalArgumentException(
                    "Aggiornamenti importati incompleti");
        }

        boolean endTimesProvided = p.containsKey("importedEndTime");

        if (endTimesProvided
                && importedEndTimes.size() != importedIds.size()) {

            throw new IllegalArgumentException(
                    "Orari finali delle attivita' importate non coerenti");
        }

        for (int i = 0; i < importedIds.size(); i++) {

            imported.add(
                    new ImportedRow(
                            importedIds.get(i),
                            at(p, "importedCount", i),
                            at(p, "importedType", i),
                            endTimesProvided
                                    ? importedEndTimes.get(i)
                                    : ""));
        }
        return new ReportForm(value(p, "expectedVersion"), manual, imported,
                new Counts(value(p, "totalDistinctBeneficiaries"), value(p, "withDisability"),
                        value(p, "thirdCountryNationals"), value(p, "foreignersAndMinorities"), value(p, "homeless"),
                        value(p, "minors"), value(p, "adults18To64"), value(p, "seniors65Plus"),
                        value(p, "familyUnits"), value(p, "women"), value(p, "men"),
                        value(p, "adults18To29"), value(p, "adults30To64"), value(p, "seniorsOver65"),
                        new SheetFields(value(p, "birthPlace"), value(p, "birthDate"), value(p, "fiscalCode"),
                                value(p, "profession"), value(p, "contract"), value(p, "level"), value(p, "hourlyCost"),
                                value(p, "hoursWorked"), value(p, "publicServiceHouseholds"),
                                value(p, "privateServiceHouseholds"))),
                value(p, "note"));
    }

    SaveQuarterlyReportCommand command() {
        return new SaveQuarterlyReportCommand(Long.parseLong(expectedVersion),
                manual.stream().map(ManualRow::command).toList(), imported.stream().map(ImportedRow::command).toList(),
                counts.command(), note.isBlank() ? null : ReportNote.valueOf(note));
    }

    static ImportActivitiesCommand importCommand(MultiValueMap<String, String> p) {
        var rows = p
                .getOrDefault("selected", List.of()).stream().map(id -> new ImportActivityInput(UUID.fromString(id),
                        Integer.parseInt(value(p, "count_" + id)), BeneficiaryType.valueOf(value(p, "type_" + id))))
                .toList();
        return new ImportActivitiesCommand(Long.parseLong(value(p, "expectedVersion")), rows);
    }

    private static String at(MultiValueMap<String, String> p, String key, int i) {
        return p.get(key).get(i);
    }

    static String value(MultiValueMap<String, String> p, String key) {
        return str(p.getFirst(key));
    }

    private static String str(Object x) {
        return Objects.toString(x, "");
    }

    private static UUID uuid(String x) {
        return x.isBlank() ? null : UUID.fromString(x);
    }

    private static Integer optional(String x) {
        return x.isBlank() ? null : Integer.valueOf(x);
    }
}
