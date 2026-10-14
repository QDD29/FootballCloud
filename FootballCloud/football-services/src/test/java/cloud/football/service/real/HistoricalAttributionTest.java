package cloud.football.service.real;
import cloud.football.persistence.real.RealPlayerMatch;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class HistoricalAttributionTest {
    @Test public void everyReviewedRulePreservesSourceAndStatistics() throws Exception {
        int count=0;
        try(BufferedReader reader=new BufferedReader(new InputStreamReader(getClass().getResourceAsStream("/real/historical-attribution.tsv"),StandardCharsets.UTF_8))) {
            String line;
            while((line=reader.readLine())!=null) {
                if(line.startsWith("#")||line.isEmpty())continue;
                String[] r=line.split("\\t",-1);RealPlayerMatch stat=row(r);
                Set<String> participants=new HashSet<>();
                if(!r[6].isEmpty())participants.add(r[6].substring(r[6].lastIndexOf(':')+1));
                assertTrue(HistoricalAttribution.apply(stat,participants));
                assertEquals(r[6].isEmpty()?null:r[6],stat.matchTeamId);assertEquals(r[7],stat.attributionQuality);
                assertEquals(r[3],stat.sourceGroupingTeamId);assertEquals(Integer.valueOf(7),stat.goals);assertEquals("source",stat.rawJson);
                RealPlayerMatch anotherPackage=row(r);anotherPackage.packageHash="other-package";
                assertFalse(HistoricalAttribution.apply(anotherPackage,participants));
                assertEquals(r[4].isEmpty()?null:r[4],anotherPackage.matchTeamId);
                count++;
            }
        }
        assertEquals(319,count);
    }
    private static RealPlayerMatch row(String[] r) {
        RealPlayerMatch stat=new RealPlayerMatch();stat.packageHash=r[0];stat.playerId=r[1];stat.matchId=r[2];
        stat.sourceGroupingTeamId=r[3];stat.matchTeamId=r[4].isEmpty()?null:r[4];stat.attributionQuality=r[5];stat.goals=7;stat.rawJson="source";return stat;
    }
}
