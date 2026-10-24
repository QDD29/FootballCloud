package cloud.football.service.analytics;

import java.math.BigDecimal;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class AnalyticsProjectionTest {
    @Test public void per90UsesOnlySourceAlignedKnownRowsAndNeverDividesByZero() {
        AnalyticsPlayer.Accumulator metric=new AnalyticsPlayer.Accumulator();
        metric.add(decimal("1"),decimal("90"));metric.add(null,decimal("90"));metric.add(decimal("2"),null);
        AnalyticsPlayer.Cell result=metric.freeze();assertEquals(decimal("3"),result.total);
        assertEquals(0,decimal("1").compareTo(result.value(true)));assertEquals(decimal("90"),result.pairedMinutes);
        assertEquals(1,result.coverage(true).get("knownRows"));assertEquals(3,result.coverage(true).get("totalRows"));
        assertEquals("PARTIAL",result.coverage(true).get("quality"));
        AnalyticsPlayer.Accumulator zero=new AnalyticsPlayer.Accumulator();zero.add(BigDecimal.ZERO,BigDecimal.ZERO);
        assertEquals(BigDecimal.ZERO,zero.freeze().value(false));assertNull(zero.freeze().value(true));
    }
    @Test @SuppressWarnings("unchecked") public void percentileTiesAndMedianUseAllValidPlayersBeforeAnyRepresentation() {
        List<AnalyticsPlayer> players=Arrays.asList(player("A","1","2",null),player("B","1","4",null),player("C","3","6",null),player("MISSING",null,"1",null));
        Map<String,Object> result=project(players,false);List<Map<String,Object>> points=(List<Map<String,Object>>)result.get("points");
        Map<String,Object> summary=(Map<String,Object>)result.get("summary");
        assertEquals(4,summary.get("total"));assertEquals(4,summary.get("eligible"));assertEquals(3,summary.get("valid"));
        assertEquals(decimal("1"),summary.get("medianX"));assertEquals(decimal("4"),summary.get("medianY"));
        assertEquals(decimal("33.33"),points.get(0).get("percentileX"));assertEquals(points.get(0).get("percentileX"),points.get(1).get("percentileX"));
        assertEquals(decimal("83.33"),points.get(2).get("percentileX"));
        assertFalse(((List<String>)result.get("representativeIds")).contains("MISSING"));
        assertEquals("MISSING_X:goals",((List<Map<String,Object>>)result.get("excluded")).get(0).get("reason"));
    }
    @Test @SuppressWarnings("unchecked") public void zeroIsKnownButMissingThirdAxisExcludesAndSinglePlayerHasNeutralPercentile() {
        List<AnalyticsPlayer> players=Arrays.asList(player("A","0","0","0"),player("B","1","1",null));
        Map<String,Object> result=project(players,true);List<Map<String,Object>> points=(List<Map<String,Object>>)result.get("points");
        assertEquals(1,points.size());assertEquals(BigDecimal.ZERO,points.get(0).get("z"));
        assertEquals(decimal("50.00"),points.get(0).get("percentileZ"));
        assertEquals("MISSING_Z:saves",((List<Map<String,Object>>)result.get("excluded")).get(0).get("reason"));
    }
    @Test @SuppressWarnings("unchecked") public void sourceBackedMultiTeamMembershipSurvivesTeamFiltering() {
        Map<String,AnalyticsPlayer.Cell> cells=new HashMap<>();cells.put("goals",cell("1"));cells.put("fplAssists",cell("2"));
        Map<String,String> clubs=new LinkedHashMap<>();clubs.put("OLD","Old Club");clubs.put("NEW","New Club");
        AnalyticsPlayer transfer=new AnalyticsPlayer("P","Player","MID",clubs,decimal("900"),"FPL_R2",cells);
        Map<String,Object> result=AnalyticsProjection.project(Arrays.asList(transfer),"REAL",axes(false),false,900,"MID","OLD");
        List<Map<String,Object>> points=(List<Map<String,Object>>)result.get("points");assertEquals(1,points.size());assertEquals(Arrays.asList("OLD","NEW"),points.get(0).get("teamIds"));
        assertTrue(((List<?>)AnalyticsProjection.project(Arrays.asList(transfer),"REAL",axes(false),false,901,null,null).get("points")).isEmpty());
    }
    @Test @SuppressWarnings("unchecked") public void lowerCardCountsAreBeneficialAndConstantTiesStayAtFiftiethPercentile() {
        List<AnalyticsPlayer> players=new ArrayList<>();
        for(int i=0;i<20;i++) {
            Map<String,AnalyticsPlayer.Cell> metrics=new HashMap<>();metrics.put("redCards",cell(String.valueOf(i)));metrics.put("yellowCards",cell("2"));
            players.add(new AnalyticsPlayer(String.format("P%02d",i),"Player "+i,"MID",Collections.emptyMap(),decimal("900"),"FPL_R2",metrics));
        }
        List<AnalyticsMetric> axes=Arrays.asList(AnalyticsMetric.require("REAL","redCards"),AnalyticsMetric.require("REAL","yellowCards"));
        Map<String,Object> result=AnalyticsProjection.project(players,"REAL",axes,false,0,null,null);
        assertEquals("P00",((List<String>)result.get("representativeIds")).get(0));
        List<Map<String,Object>> points=(List<Map<String,Object>>)result.get("points");
        assertEquals(decimal("2.50"),points.get(0).get("percentileX"));assertEquals(decimal("97.50"),points.get(19).get("percentileX"));
        assertEquals(decimal("50.00"),points.get(0).get("percentileY"));
        assertTrue(((List<String>)points.get(0).get("reasons")).get(0).contains("有利端"));
        assertFalse(((List<String>)points.get(19).get("reasons")).get(0).contains("有利端"));
    }
    @Test @SuppressWarnings("unchecked") public void knownPlAssistWithoutMinutesEntersUnthresholdedTotalsButNeverPer90() {
        Map<String,AnalyticsPlayer.Cell> metrics=new HashMap<>();metrics.put("plGoalAssists",cell("3"));
        AnalyticsPlayer player=new AnalyticsPlayer("PL_ONLY","Archive Player","MID",Collections.emptyMap(),null,"PL_R4",metrics);
        List<AnalyticsMetric> axes=Arrays.asList(AnalyticsMetric.require("REAL","plGoalAssists"),AnalyticsMetric.require("REAL","plGoalAssists"));
        Map<String,Object> total=AnalyticsProjection.project(Arrays.asList(player),"REAL",axes,false,0,null,null);
        assertEquals(1,((List<?>)total.get("points")).size());assertNull(((List<Map<String,Object>>)total.get("points")).get(0).get("minutes"));
        Map<String,Object> per90=AnalyticsProjection.project(Arrays.asList(player),"REAL",axes,true,0,null,null);
        assertTrue(((List<?>)per90.get("points")).isEmpty());assertEquals("MISSING_X:plGoalAssists",((List<Map<String,Object>>)per90.get("excluded")).get(0).get("reason"));
        Map<String,Object> thresholded=AnalyticsProjection.project(Arrays.asList(player),"REAL",axes,false,900,null,null);
        assertEquals("MINUTES_UNKNOWN",((List<Map<String,Object>>)thresholded.get("excluded")).get(0).get("reason"));
    }
    private static Map<String,Object> project(List<AnalyticsPlayer> players,boolean third){return AnalyticsProjection.project(players,"REAL",axes(third),false,0,null,null);}
    private static List<AnalyticsMetric> axes(boolean third){List<AnalyticsMetric> axes=new ArrayList<>(Arrays.asList(AnalyticsMetric.require("REAL","goals"),AnalyticsMetric.require("REAL","fplAssists")));if(third)axes.add(AnalyticsMetric.require("REAL","saves"));return axes;}
    private static AnalyticsPlayer player(String id,String x,String y,String z){Map<String,AnalyticsPlayer.Cell> metrics=new HashMap<>();metrics.put("goals",cell(x));metrics.put("fplAssists",cell(y));if(z!=null)metrics.put("saves",cell(z));return new AnalyticsPlayer(id,id,"MID",Collections.emptyMap(),decimal("900"),"FPL_R2",metrics);}
    private static AnalyticsPlayer.Cell cell(String value){return new AnalyticsPlayer.Cell(decimal(value),null,null,value==null?0:1,1,0);}
    private static BigDecimal decimal(String value){return value==null?null:new BigDecimal(value);}
}
