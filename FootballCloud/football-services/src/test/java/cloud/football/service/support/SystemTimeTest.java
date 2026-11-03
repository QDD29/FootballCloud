package cloud.football.service.support;
import cloud.football.persistence.simulation.Scenario;
import java.time.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class SystemTimeTest {
 @Test public void runtimeClockIgnoresLegacySaveTimeWithoutRewritingHistory(){Scenario s=new Scenario();s.simulationClock=1;long before=System.currentTimeMillis(),now=SystemTime.now(s),after=System.currentTimeMillis();assertTrue(now>=before&&now<=after);assertEquals(1,s.simulationClock);SystemTime.capture(s);assertTrue(SystemTime.now(s)>=before);assertEquals(1,s.simulationClock);assertEquals("SYSTEM",SystemTime.facts(s).get("timeSource"));}
 @Test public void explicitTestClockHasALocalDateAndDoesNotAffectOtherScenarios(){Scenario fixed=new Scenario(),live=new Scenario();fixed.simulationClock=123;SystemTime.capture(fixed,Clock.fixed(Instant.parse("2026-12-31T16:01:00Z"),ZoneId.of("Asia/Shanghai")));assertEquals(LocalDate.of(2027,1,1),SystemTime.today(fixed));assertEquals("Asia/Shanghai",SystemTime.facts(fixed).get("timeZone"));assertEquals(123,fixed.simulationClock);assertTrue(Math.abs(SystemTime.now(live)-System.currentTimeMillis())<1000);}
 @Test public void modelPromptAlwaysContainsCurrentSystemDateZoneAndSourcePolicy(){String prompt=SystemTime.prompt();assertTrue(prompt.contains(LocalDate.now().toString()));assertTrue(prompt.contains(ZoneId.systemDefault().getId()));assertTrue(prompt.contains("操作系统时钟"));assertTrue(prompt.contains("旧合同与历史记录的日期保留"));}
 @Test public void stableDateKeyDoesNotChangeEverySecondButDoesChangeAtLocalMidnight(){assertEquals(SystemTime.dateKey("2026-10-27T02:00:00Z","Asia/Shanghai"),SystemTime.dateKey("2026-10-27T02:00:01Z","Asia/Shanghai"));assertNotEquals(SystemTime.dateKey("2026-10-27T15:59:59Z","Asia/Shanghai"),SystemTime.dateKey("2026-10-27T16:00:00Z","Asia/Shanghai"));}
}
