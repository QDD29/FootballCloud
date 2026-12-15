package cloud.football.service.game;
import cloud.football.persistence.game.*;
import cloud.football.persistence.simulation.*;
import cloud.football.service.simulation.SimulationPlayerLinks;
import cloud.football.service.support.Json;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class ConfirmedPlayerLinksTest {
 @Test public void marketTargetUsesSourceAndConfirmedLinksOnly(){
  Map<String,String> links=Collections.singletonMap("g1","r1");
  SimulationPlayer player=new SimulationPlayer();
  player.originType="GAME";player.subjectRef="g1";player.displayName="Same name";
  assertTrue(SimulationPlayerLinks.matchesTarget(player,"GAME","g1",links));
  assertTrue(SimulationPlayerLinks.matchesTarget(player,"REAL","r1",links));
  assertFalse(SimulationPlayerLinks.matchesTarget(player,"REAL","g1",links));
  assertFalse(SimulationPlayerLinks.matchesTarget(player,"GAME","Same name",links));
  assertFalse(SimulationPlayerLinks.matchesTarget(player,"REAL","r2",links));
  player.originType="REAL";player.subjectRef="r1";
  assertTrue(SimulationPlayerLinks.matchesTarget(player,"GAME","g1",links));
  assertFalse(SimulationPlayerLinks.matchesTarget(player,"GAME","g1",Collections.<String,String>emptyMap()));
 }

 static PlayerIdentityMatch match(String g,String r,String status,String version){PlayerIdentityMatch m=new PlayerIdentityMatch();m.gamePlayerId=g;m.realPlayerId=r;m.status=status;m.mappingVersion=version;return m;}
 @Test public void onlyUnambiguousConfirmedVersionMappingsCanOpenRealProfile()throws Exception{final List<PlayerIdentityMatch> rows=Arrays.asList(match("g1","r1","CONFIRMED","v"),match("g2","r2","PENDING","v"),match("g3","r3","CONFIRMED","old"),match("g4","r4","CONFIRMED","v"),match("g4","r5","CONFIRMED","v"),match("g6","r6","CONFIRMED","v"),match("g7","r6","CONFIRMED","v"));GameServiceBean game=new GameServiceBean();java.lang.reflect.Field f=GameServiceBean.class.getDeclaredField("repo");f.setAccessible(true);f.set(game,new GameRepository(){@Override public List<PlayerIdentityMatch> confirmedForVersion(String v){return rows;}});Map<String,String> result=game.confirmedRealPlayerLinks("v");assertEquals(Collections.singletonMap("g1","r1"),result);}
 @Test public void unmappedGamePlayerKeepsItsOwnGameProfileAndPortrait(){Scenario s=new Scenario();s.gameSnapshotId="snapshot";s.catalogPublicationId="real-release";SimulationPlayer p=new SimulationPlayer();p.originType="GAME";p.subjectRef="GAME:FC26:PLAYER:1";com.fasterxml.jackson.databind.JsonNode profile=Json.MAPPER.valueToTree(SimulationPlayerLinks.profile(s,p,Collections.<String,String>emptyMap()));assertTrue(profile.path("realPlayerId").isNull());assertEquals(p.subjectRef,profile.path("portraitId").asText());assertEquals("snapshot",profile.path("gameSnapshotId").asText());}
}
