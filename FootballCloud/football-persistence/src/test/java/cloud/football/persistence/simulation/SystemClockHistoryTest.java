package cloud.football.persistence.simulation;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class SystemClockHistoryTest {
 static class Repo extends SimulationRepository {List<MembershipHistory> rows=new ArrayList<>();public List<MembershipHistory> history(String scenario,String player){return rows;}}
 @Test public void oldFutureSimulationIntervalIsArchivedWithoutNegativeDurationOrRewritingItsStart(){Repo r=new Repo();MembershipHistory h=new MembershipHistory();h.validFrom=20000;h.initializationEvidence="original evidence";r.rows.add(h);r.closeHistory("scene","player",10000);assertEquals(20000,h.validFrom);assertEquals(Long.valueOf(20000),h.validTo);assertTrue(h.initializationEvidence.startsWith("original evidence"));assertTrue(h.initializationEvidence.contains("SYSTEM_CLOCK_CLOSURE:"));}
 @Test public void ordinaryAndAlreadyClosedHistoryKeepTheirExistingMeaning(){Repo r=new Repo();MembershipHistory open=new MembershipHistory();open.validFrom=1000;MembershipHistory closed=new MembershipHistory();closed.validFrom=100;closed.validTo=200L;r.rows.add(open);r.rows.add(closed);r.closeHistory("scene","player",5000);assertEquals(Long.valueOf(5000),open.validTo);assertEquals(Long.valueOf(200),closed.validTo);assertNull(open.initializationEvidence);}
}
