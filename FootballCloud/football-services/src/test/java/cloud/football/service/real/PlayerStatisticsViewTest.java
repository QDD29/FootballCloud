package cloud.football.service.real;

import cloud.football.persistence.real.RealMatch;
import cloud.football.persistence.real.RealPlayerMatch;
import java.util.*;
import java.math.BigDecimal;
import org.junit.Test;
import static org.junit.Assert.*;

public class PlayerStatisticsViewTest {
    @Test public void advancedMetricsKeepSourceCoverageAndDoNotReplaceUnknownWithZero() {
        RealPlayerMatch a=new RealPlayerMatch();a.starts=1;a.yellowCards=0;
        a.rawJson="{\"expected_goals\":\"0.12\",\"expected_assists\":\"\",\"tackles\":\"2\"}";
        RealPlayerMatch b=new RealPlayerMatch();b.rawJson="{\"expected_goals\":\"0.21\",\"tackles\":\"\"}";
        Map<String,Object> total=PlayerStatisticsView.totals(Arrays.asList(a,b));
        assertEquals(new BigDecimal("0.33"),total.get("expectedGoals"));assertEquals(2,total.get("expectedGoalsKnownRows"));
        assertNull(total.get("expectedAssists"));assertEquals(0,total.get("expectedAssistsKnownRows"));
        assertEquals(new BigDecimal("2"),total.get("tackles"));assertEquals(1,total.get("tacklesKnownRows"));
        assertEquals(0,total.get("yellowCards"));assertNull(total.get("redCards"));assertEquals("FPL_R2",total.get("sourceDefinition"));
    }
    @Test public void unknownValuesAreNotInventedZeros() {
        Map<String,Object> empty=PlayerStatisticsView.totals(Collections.emptyList());
        assertNull(empty.get("goals")); assertNull(empty.get("minutes"));
        RealPlayerMatch missing=new RealPlayerMatch();
        assertNull(PlayerStatisticsView.totals(Arrays.asList(missing)).get("fplAssists"));
        missing.goals=0; missing.minutes=0;
        Map<String,Object> known=PlayerStatisticsView.totals(Arrays.asList(missing));
        assertEquals(0,known.get("goals")); assertEquals(0,known.get("appearancesMinutesPositive"));
        assertEquals(1,known.get("goalsKnownRows"));
    }
    @Test public void totalsKeepZeroMinuteEventsAndReportCoverage() {
        RealPlayerMatch played=new RealPlayerMatch(); played.minutes=60; played.goals=2; played.fplAssists=1;
        RealPlayerMatch zero=new RealPlayerMatch(); zero.minutes=0; zero.goals=0;
        Map<String,Object> result=PlayerStatisticsView.totals(Arrays.asList(played,zero));
        assertEquals(60,result.get("minutes")); assertEquals(1,result.get("appearancesMinutesPositive"));
        assertEquals(2,result.get("observedRows")); assertEquals(1,result.get("assistsKnownRows"));
    }
    @Test public void opponentsComeFromValidatedMembershipNotSourceGrouping() {
        RealMatch match=new RealMatch(); match.homeTeamId="HOME"; match.awayTeamId="AWAY";
        match.kickoffUtc="2026-05-24T15:00:00Z"; match.gameweek=38; match.homeGoals=2; match.awayGoals=1;
        RealPlayerMatch stat=new RealPlayerMatch(); stat.sourceGroupingTeamId="HOME";
        Map<String,Object> row=new HashMap<>();
        PlayerStatisticsView.attachFixture(row,stat,match);
        assertNull(row.get("opponentTeamId")); assertNull(row.get("venue"));
        assertEquals(2,row.get("homeGoals")); assertEquals(match.kickoffUtc,row.get("kickoffUtc"));
        stat.matchTeamId="AWAY"; PlayerStatisticsView.attachFixture(row,stat,match);
        assertEquals("HOME",row.get("opponentTeamId")); assertEquals("AWAY",row.get("venue"));
    }
}
