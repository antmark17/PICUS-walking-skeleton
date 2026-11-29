package it.picus.requests.web;

import it.picus.catalog.api.MeasureLookup;
import it.picus.providers.api.ProviderOfferUseCases;
import it.picus.reporting.api.*;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.ui.ExtendedModelMap;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OptStatisticsPresentationTest {
    @Test void periodFilterDoesNotOpenEditorAndExistingRecordRetainsVersion() {
        var statistics=mock(OptStatisticsUseCases.class);
        var offers=mock(ProviderOfferUseCases.class);
        var measures=mock(MeasureLookup.class);
        @SuppressWarnings("unchecked") ObjectProvider<it.picus.reporting.api.MeasureLookup> reporting=mock(ObjectProvider.class);
        @SuppressWarnings("unchecked") ObjectProvider<OptMeasureEligibilityLookup> eligibility=mock(ObjectProvider.class);
        var controller=new OptStatisticsController(statistics,offers,measures,reporting,eligibility);
        UUID org=UUID.randomUUID(), measure=UUID.randomUUID();
        var counts=new BeneficiaryStatisticsDto(5,1,1,1,0,null,null,null,null);
        var row=new OptMeasureStatisticsDto(UUID.randomUUID(),org,measure,2026,3,counts,Instant.now(),4);
        var other=new OptMeasureStatisticsDto(UUID.randomUUID(),org,measure,2026,2,counts,Instant.now(),0);
        when(statistics.listMine()).thenReturn(List.of(row,other));
        when(offers.listMine()).thenReturn(List.of());
        var filter=new ExtendedModelMap();
        assertEquals("opt/statistics",controller.list(2026,3,"",false,filter,()->"opt_a"));
        assertEquals(List.of(row),filter.get("statisticsRows"));
        assertEquals(false,filter.get("showEditor"));
        var edit=new ExtendedModelMap();
        assertEquals("opt/statistics",controller.list(2026,3,measure.toString(),true,edit,()->"opt_a"));
        assertEquals(true,edit.get("showEditor"));
        var form=(OptStatisticsController.StatisticsForm)edit.get("statsForm");
        assertEquals("4",form.expectedVersion());
        assertEquals("5",form.totalDistinctBeneficiaries());
        var create=new ExtendedModelMap();
        controller.list(2026,4,measure.toString(),true,create,()->"opt_a");
        assertEquals("",((OptStatisticsController.StatisticsForm)create.get("statsForm")).expectedVersion());
        verify(statistics,never()).saveForMeasure(any(),anyInt(),anyInt(),any());
    }
}
