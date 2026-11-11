package cloud.football.ingestion.real;
import org.junit.Test;import static org.junit.Assert.*;import com.fasterxml.jackson.databind.node.*;import java.util.*;
public class FplSnapshotTest {
 public static ObjectNode fixture(){ObjectNode bootstrap=FplSnapshot.JSON.createObjectNode();ArrayNode teams=bootstrap.putArray("teams");for(int i=1;i<=20;i++)teams.addObject().put("id",i).put("code",100+i).put("name","Team "+i);
  bootstrap.putArray("events").addObject().put("deadline_time","2026-08-14T17:00:00Z");bootstrap.putArray("elements").addObject().put("id",1).put("code",999).put("team",1).put("web_name","Player").put("element_type",3);
  ArrayNode fixtures=FplSnapshot.JSON.createArrayNode();fixtures.addObject().put("id",1).put("code",12345).put("team_h",1).put("team_a",2).put("finished",true).put("team_h_score",2).put("team_a_score",0).put("kickoff_time","2026-08-15T12:00:00Z");
  ObjectNode history=FplSnapshot.JSON.createObjectNode();history.putArray("history").addObject().put("fixture",1).put("opponent_team",2).put("was_home",true).put("minutes",90).put("goals_scored",0).put("assists",1);
  Map<Integer,com.fasterxml.jackson.databind.JsonNode> histories=new HashMap<>();histories.put(1,history);return FplSnapshot.assemble(bootstrap,fixtures,histories);
 }
 @Test public void derivesSeasonAndRetainsTrueZeroAndMissing(){ObjectNode data=fixture();assertEquals("2026-27",data.path("season").asText());assertEquals(0,data.path("histories").path("1").path(0).path("goals_scored").asInt());assertFalse(data.path("histories").path("1").path(0).has("saves"));}
 @Test(expected=IllegalArgumentException.class) public void refusesOrphanMatch(){ObjectNode data=fixture();((ObjectNode)data.path("histories").path("1").path(0)).put("fixture",123);FplSnapshot.validate(data);}
 @Test(expected=IllegalArgumentException.class) public void refusesWrongOpponent(){ObjectNode data=fixture();((ObjectNode)data.path("histories").path("1").path(0)).put("opponent_team",3);FplSnapshot.validate(data);}
 @Test(expected=IllegalArgumentException.class) public void refusesDuplicateCodes(){ObjectNode data=fixture();((ObjectNode)data.path("teams").path(1)).put("code",101);FplSnapshot.validate(data);}
 @Test(expected=IllegalArgumentException.class) public void refusesMissingFinalScore(){ObjectNode data=fixture();((ObjectNode)data.path("matches").path(0)).putNull("team_h_score");FplSnapshot.validate(data);}
 @Test(expected=IllegalArgumentException.class) public void refusesNegativeStatistics(){ObjectNode data=fixture();((ObjectNode)data.path("histories").path("1").path(0)).put("minutes",-1);FplSnapshot.validate(data);}
}
