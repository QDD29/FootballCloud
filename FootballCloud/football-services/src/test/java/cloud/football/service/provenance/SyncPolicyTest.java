package cloud.football.service.provenance;
import org.junit.Test;import static org.junit.Assert.*;import cloud.football.service.support.Json;import cloud.football.domain.DomainException;import com.fasterxml.jackson.databind.node.*;import java.time.*;
public class SyncPolicyTest {
 @Test public void selectsNextTimeAndDoesNotReplayCurrentMinute(){long now=Instant.parse("2026-11-04T08:00:00Z").toEpochMilli();assertEquals(Instant.parse("2026-11-04T20:00:00Z").toEpochMilli(),SyncPolicy.next("04:00,16:00","Asia/Shanghai",now));}
 @Test(expected=DomainException.class) public void invalidTimeRejected(){SyncPolicy.next("25:00","Asia/Shanghai",0);}
 @Test(expected=DomainException.class) public void invalidZoneRejected(){SyncPolicy.next("04:00","bad/zone",0);}
 @Test public void dstDoesNotLoseNextDay(){long now=Instant.parse("2026-03-08T06:50:00Z").toEpochMilli();assertTrue(SyncPolicy.next("02:30","America/New_York",now)>now);}
 private ObjectNode data(){ObjectNode d=Json.MAPPER.createObjectNode().put("season","2026-27");d.putArray("players").addObject().put("id",1).put("web_name","Original");return d;}
 @Test public void overrideChangesCopyAndKeepsSource(){ObjectNode source=data(),copy=source.deepCopy(),fields=Json.MAPPER.createObjectNode().put("web_name","Corrected");SyncPolicy.patch(copy,"players","1",fields);assertEquals("Original",source.path("players").path(0).path("web_name").asText());assertEquals("Corrected",copy.path("players").path(0).path("web_name").asText());}
 @Test(expected=DomainException.class) public void cannotRewriteIdentifiers(){SyncPolicy.patch(data(),"players","1",Json.MAPPER.createObjectNode().put("code",999));}
 @Test(expected=DomainException.class) public void cannotCoerceTextIntoBoolean(){ObjectNode d=Json.MAPPER.createObjectNode();d.putArray("matches").addObject().put("id",1);SyncPolicy.patch(d,"matches","1",Json.MAPPER.createObjectNode().put("finished","false"));}
 @Test public void retiredPlayerOverridesDoNotBreakNextSeason(){ObjectNode overrides=Json.MAPPER.createObjectNode();overrides.putObject("2026-27|players/999").put("web_name","Old");SyncPolicy.overrides(data(),overrides);}
 @Test public void seasonLocalElementIdsNeverApplyOverridesToNextSeason(){ObjectNode d=data(),overrides=Json.MAPPER.createObjectNode();overrides.putObject("2025-26|players/1").put("web_name","Wrong player");SyncPolicy.overrides(d,overrides);assertEquals("Original",d.path("players").path(0).path("web_name").asText());overrides.putObject("2026-27|players/1").put("web_name","Corrected");SyncPolicy.overrides(d,overrides);assertEquals("Corrected",d.path("players").path(0).path("web_name").asText());}
}
