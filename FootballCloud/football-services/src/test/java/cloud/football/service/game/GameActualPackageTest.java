package cloud.football.service.game;

import cloud.football.contracts.ApiRequest;
import cloud.football.contracts.ApiResponse;
import cloud.football.persistence.game.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;

/** Source-to-entity-to-response regression. Run with -Dfc.zip=<actual local package>. */
public class GameActualPackageTest {
 private static final String Kepa="GAME:FC26:PLAYER:206585";
 private static class CapturingRepository extends GameRepository {
  GameSnapshot snapshot;GamePlayerSnapshot player;GameRosterSnapshot roster;
  final Map<String,GameAttributeDefinition> defs=new LinkedHashMap<String,GameAttributeDefinition>();
  final List<GameAttributeValue> values=new ArrayList<GameAttributeValue>();
  @Override public GameSnapshot snapshot(String id){return snapshot!=null&&snapshot.snapshotId.equals(id)?snapshot:null;}
  @Override public GameTeam team(String id){return null;}
  @Override public GamePlayer player(String id){return null;}
  @Override public GameAttributeDefinition definition(String id){return defs.get(id);}
  @Override public List<GameAttributeDefinition> definitions(String version){return new ArrayList<GameAttributeDefinition>(defs.values());}
  @Override public GamePlayerSnapshot playerSnapshot(String sid,String id){return Kepa.equals(id)?player:null;}
  @Override public GameRosterSnapshot roster(String sid,String id){return Kepa.equals(id)?roster:null;}
  @Override public List<GameAttributeValue> values(String sid,String id){return Kepa.equals(id)?values:Collections.<GameAttributeValue>emptyList();}
  @Override public List<PlayerIdentityMatch> matches(String id){return Collections.emptyList();}
  @Override public void save(Object entity){
   if(entity instanceof GameSnapshot)snapshot=(GameSnapshot)entity;
   else if(entity instanceof GameAttributeDefinition){GameAttributeDefinition d=(GameAttributeDefinition)entity;defs.put(d.definitionId,d);}
   else if(entity instanceof GamePlayerSnapshot && Kepa.equals(((GamePlayerSnapshot)entity).gamePlayerId))player=(GamePlayerSnapshot)entity;
   else if(entity instanceof GameRosterSnapshot && Kepa.equals(((GameRosterSnapshot)entity).gamePlayerId))roster=(GameRosterSnapshot)entity;
   else if(entity instanceof GameAttributeValue && Kepa.equals(((GameAttributeValue)entity).gamePlayerId))values.add((GameAttributeValue)entity);
  }
  @Override public void flush(){}
 }
 private static String sha256(Path file)throws Exception{MessageDigest md=MessageDigest.getInstance("SHA-256");try(InputStream in=Files.newInputStream(file)){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)md.update(b,0,n);}StringBuilder s=new StringBuilder();for(byte b:md.digest())s.append(String.format("%02x",b&255));return s.toString();}
 @Test public void actualG1RawValueReachesAttributeResponseWithoutDecodingUnknown()throws Exception{
  String property=System.getProperty("fc.zip");org.junit.Assume.assumeTrue(property!=null&&Files.isRegularFile(Paths.get(property)));
  Path zip=Paths.get(property);GameServiceBean service=new GameServiceBean();CapturingRepository repo=new CapturingRepository();
  Field field=GameServiceBean.class.getDeclaredField("repo");field.setAccessible(true);field.set(service,repo);
  service.importZip(zip,"actual-regression-snapshot",sha256(zip));
  assertEquals(546,repo.snapshot.playerCount);assertEquals(20,repo.snapshot.teamCount);
  ApiRequest r=new ApiRequest();r.method="GET";r.path="/game/players/"+Kepa+"/attributes";r.query.put("snapshotId","actual-regression-snapshot");r.requestId="actual-regression";
  ApiResponse response=service.handle(r,null);JsonNode data=new ObjectMapper().readTree(response.json).path("data");assertEquals(200,response.status);
  assertEquals("Kepa",data.path("name").asText());assertEquals(149,data.path("attributes").size());
  JsonNode rating=null,acceleration=null,foot=null;
  for(JsonNode a:data.path("attributes")){String code=a.path("rawCode").asText();if("overallrating".equals(code))rating=a;else if("acceleration".equals(code))acceleration=a;else if("preferredfoot".equals(code))foot=a;}
  assertNotNull(rating);assertEquals("79",rating.path("rawValue").asText());assertEquals(79,rating.path("numericValue").asInt());assertEquals("APPROVED",rating.path("interpretationStatus").asText());
  assertNotNull(acceleration);assertEquals("38",acceleration.path("rawValue").asText());assertEquals(38,acceleration.path("numericValue").asInt());
  assertNotNull(foot);assertEquals("1",foot.path("rawValue").asText());assertTrue(foot.path("numericValue").isNull());assertEquals("PENDING",foot.path("interpretationStatus").asText());
 }
}
