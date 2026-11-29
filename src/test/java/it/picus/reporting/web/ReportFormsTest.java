package it.picus.reporting.web;

import it.picus.reporting.api.*;
import java.time.*;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.util.LinkedMultiValueMap;
import static org.junit.jupiter.api.Assertions.*;

class ReportFormsTest {
    private LinkedMultiValueMap<String,String> form(){
        var p=new LinkedMultiValueMap<String,String>();p.add("expectedVersion","7");
        for(String k:new String[]{"totalDistinctBeneficiaries","withDisability","thirdCountryNationals","foreignersAndMinorities","homeless"})p.add(k,"0");
        return p;
    }
    @Test void versionAndOptionalCountsArePreserved(){var c=ReportForm.parse(form()).command();assertEquals(7,c.expectedVersion());assertNull(c.statistics().minors());assertNull(c.statistics().familyUnits());assertNull(c.note());assertTrue(c.manualActivities().isEmpty());}
    @Test void manualActivityIsMappedWithoutActorId(){var p=form();UUID m=UUID.randomUUID();String[] keys={"manualId","manualDate","manualStart","manualEnd","manualMeasure","manualMunicipality","manualMode","manualOrganization","manualCount","manualType"};String[] values={"","2026-10-10","09:00","10:00",m.toString(),"Napoli","IN_PERSON","","3","FAMILY"};for(int i=0;i<keys.length;i++)p.add(keys[i],values[i]);var a=ReportForm.parse(p).command().manualActivities().getFirst();assertEquals(m,a.measureId());assertNull(a.id());assertNull(a.organizationId());assertEquals(LocalDate.of(2026,10,10),a.date());assertEquals(BeneficiaryType.FAMILY,a.beneficiaryType());}
    @Test void mismatchedRowsAreRejected(){var p=form();p.add("manualId","");assertThrows(IllegalArgumentException.class,()->ReportForm.parse(p));}
    @Test void importedOnlyUpdatesCountAndType(){var p=form();UUID id=UUID.randomUUID();p.add("importedId",id.toString());p.add("importedCount","8");p.add("importedType","COLLECTIVE");assertEquals(new ImportedActivityUpdate(id,8,BeneficiaryType.COLLECTIVE),ReportForm.parse(p).command().importedActivityUpdates().getFirst());}
    @Test void importSelectionRejectsDuplicateAppointment(){var p=form();String id=UUID.randomUUID().toString();p.add("selected",id);p.add("count_"+id,"2");p.add("type_"+id,"INDIVIDUAL");assertEquals(1,ReportForm.importCommand(p).activities().size());p.add("selected",id);assertThrows(IllegalArgumentException.class,()->ReportForm.importCommand(p));}
}
