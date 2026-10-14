package cloud.football.domain.real;
import org.junit.Test;import static org.junit.Assert.*;import java.util.*;
public class StandingsCalculatorTest {
 @Test public void resultsAreCalculatedWithoutFutureNilNil(){List<StandingsCalculator.Entry> t=new StandingsCalculator().calculate(Arrays.asList(new StandingsCalculator.MatchResult("1","A","B",2,0,true),new StandingsCalculator.MatchResult("2","B","C",1,1,true),new StandingsCalculator.MatchResult("3","A","C",null,null,false)));assertEquals("A",t.get(0).teamId);assertEquals(3,t.get(0).points);assertEquals(1,t.get(0).played);assertEquals("C",t.get(1).teamId);assertEquals(1,t.get(1).points);assertEquals(-2,t.get(2).goalDifference);}
 @Test public void equalRecordsHaveSharedRank(){List<StandingsCalculator.Entry> t=new StandingsCalculator().calculate(Arrays.asList(new StandingsCalculator.MatchResult("1","Z","A",0,0,true)));assertEquals(1,t.get(0).rank);assertEquals(1,t.get(1).rank);assertTrue(t.get(0).tied);assertTrue(t.get(1).tied);}
 @Test(expected=cloud.football.domain.DomainException.class) public void duplicateMatchRejected(){StandingsCalculator.MatchResult m=new StandingsCalculator.MatchResult("1","A","B",1,0,true);new StandingsCalculator().calculate(Arrays.asList(m,m));}
}
