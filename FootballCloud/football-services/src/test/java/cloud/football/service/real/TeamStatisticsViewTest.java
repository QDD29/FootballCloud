package cloud.football.service.real;

import cloud.football.persistence.real.*;
import cloud.football.domain.real.StandingsCalculator;
import java.util.*;
import java.math.BigDecimal;
import org.junit.Test;
import static org.junit.Assert.*;

public class TeamStatisticsViewTest {
    @Test @SuppressWarnings("unchecked") public void possessionIsKnownMatchMeanAndOtherStatisticsKeepPartialCoverage() {
        RealTeamMatch a=new RealTeamMatch();a.rawJson="{\"possessionPercentage\":\"40\",\"totalPass\":\"100\",\"saves\":\"\"}";
        RealTeamMatch b=new RealTeamMatch();b.rawJson="{\"possessionPercentage\":\"60\",\"totalPass\":\"\"}";
        RealMatch m=new RealMatch();m.publicId="match";m.homeTeamId="A";m.awayTeamId="B";m.homeGoals=2;m.awayGoals=1;m.finished=true;
        Map<String,Object> result=TeamStatisticsView.overview("A",Arrays.asList(m),Arrays.asList(a,b));
        StandingsCalculator.Entry standing=(StandingsCalculator.Entry)result.get("standings");assertEquals(3,standing.points);assertEquals(1,standing.rank);
        Map<String,Map<String,Object>> metrics=(Map<String,Map<String,Object>>)result.get("teamMetrics");
        assertEquals(new BigDecimal("50.00"),metrics.get("possessionPercentage").get("value"));
        assertEquals("AVERAGE",metrics.get("possessionPercentage").get("aggregation"));
        assertEquals(new BigDecimal("100"),metrics.get("totalPass").get("value"));assertEquals("PARTIAL",metrics.get("totalPass").get("quality"));
        assertEquals(1,metrics.get("totalPass").get("knownRows"));assertNull(metrics.get("saves").get("value"));
    }
}
