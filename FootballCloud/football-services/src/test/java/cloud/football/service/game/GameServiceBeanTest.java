package cloud.football.service.game;

import cloud.football.contracts.ApiRequest;
import cloud.football.contracts.ApiResponse;
import cloud.football.contracts.Actor;
import cloud.football.domain.DomainException;
import cloud.football.ingestion.game.GameFieldDictionary;
import cloud.football.persistence.game.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;

public class GameServiceBeanTest {
 @org.junit.Test public void rawContractYearHasOnlyYearPrecision(){org.junit.Assert.assertEquals(Integer.valueOf(2027),GameServiceBean.contractYear("2027"));for(String value:new String[]{null,"","0","2027-06-30","150469","9999"})org.junit.Assert.assertNull(GameServiceBean.contractYear(value));}
 private static final String SNAPSHOT="game-test-1";
 private static final String A="GAME:FC26:PLAYER:1",B="GAME:FC26:PLAYER:2";
 private static class FakeRepository extends GameRepository {
  @Override public GameSnapshot snapshot(String id){if(!SNAPSHOT.equals(id))return null;GameSnapshot s=new GameSnapshot();s.snapshotId=id;s.status="READY";s.dictionaryVersion=GameFieldDictionary.VERSION;return s;}
  @Override public GamePlayerSnapshot playerSnapshot(String sid,String pid){if(!SNAPSHOT.equals(sid)||!(A.equals(pid)||B.equals(pid)))return null;GamePlayerSnapshot p=new GamePlayerSnapshot();p.snapshotId=sid;p.gamePlayerId=pid;p.rawJson="{\"player_name\":\""+(A.equals(pid)?"Alpha":"Beta")+"\"}";return p;}
  @Override public GameRosterSnapshot roster(String sid,String pid){GameRosterSnapshot r=new GameRosterSnapshot();r.gameTeamId="GAME:FC26:TEAM:1";return r;}
  @Override public GameAttributeDefinition definition(String id){GameAttributeDefinition d=new GameAttributeDefinition();d.definitionId=id;d.rawCode=id.substring(id.indexOf(':')+1);d.displayName=d.rawCode;d.attributeGroup="Movement";d.interpretationStatus="preferredfoot".equals(d.rawCode)?"PENDING":"APPROVED";return d;}
  @Override public GameAttributeValue value(String sid,String pid,String definitionId){if(B.equals(pid))return null;GameAttributeValue v=new GameAttributeValue();v.rawValue="88";v.numericValue=new BigDecimal("88");v.quality="PRESENT";return v;}
  @Override public List<PlayerIdentityMatch> confirmedByReal(String realId,String mappingVersion){PlayerIdentityMatch one=new PlayerIdentityMatch();one.gamePlayerId=A;one.realPlayerId=realId;one.mappingVersion=mappingVersion;one.status="REVOKED";PlayerIdentityMatch two=new PlayerIdentityMatch();two.gamePlayerId=B;two.realPlayerId=realId;two.mappingVersion=mappingVersion;two.status="CONFIRMED";return Arrays.asList(one,two);}
  @Override public List<GameAttributeValue> numericValues(String snapshotId){GameAttributeValue approved=new GameAttributeValue();approved.gamePlayerId=A;approved.definitionId=GameFieldDictionary.VERSION+":overallrating";approved.numericValue=new BigDecimal("88");GameAttributeValue pending=new GameAttributeValue();pending.gamePlayerId=A;pending.definitionId=GameFieldDictionary.VERSION+":preferredfoot";pending.numericValue=new BigDecimal("1");return Arrays.asList(approved,pending);}
  @Override public List<PlayerIdentityMatch> confirmedForVersion(String mappingVersion){PlayerIdentityMatch match=new PlayerIdentityMatch();match.gamePlayerId=A;match.realPlayerId="REAL:PL:PLAYER:1";match.status="CONFIRMED";match.mappingVersion=mappingVersion;return Arrays.asList(match);}
  @Override public GamePlayer player(String id){GamePlayer p=new GamePlayer();p.gamePlayerId=id;p.name="Alpha";return p;}
  @Override public void lockMappingRegistry(){}
  @Override public boolean mappingVersionFrozen(String version){return "UNMATCHED_V1".equals(version);}
  @Override public List<PlayerIdentityMatch> matches(String gamePlayerId){PlayerIdentityMatch match=new PlayerIdentityMatch();match.gamePlayerId=gamePlayerId;match.mappingVersion="qa-draft";match.status="CONFIRMED";return Arrays.asList(match);}
  @Override public List<PlayerIdentityMatch> identityMatches(String status,String mappingVersion){List<PlayerIdentityMatch> filtered=new ArrayList<PlayerIdentityMatch>();for(int i=0;i<101;i++){PlayerIdentityMatch match=new PlayerIdentityMatch();match.id=(long)i;match.gamePlayerId=A;match.realPlayerId="REAL:PL:PLAYER:1";match.status="CANDIDATE";match.mappingVersion=i==100?"qa-target":"qa-other";if(("ALL".equals(status)||status.equals(match.status))&&(mappingVersion==null||mappingVersion.equals(match.mappingVersion)))filtered.add(match);}return filtered.subList(0,Math.min(100,filtered.size()));}
 }
 private static GameServiceBean service()throws Exception{GameServiceBean bean=new GameServiceBean();Field f=GameServiceBean.class.getDeclaredField("repo");f.setAccessible(true);f.set(bean,new FakeRepository());return bean;}
 private static ApiRequest request(String body){ApiRequest r=new ApiRequest();r.method="POST";r.path="/game/player-comparisons";r.body=body;r.requestId="test";return r;}
 @Test public void comparisonKeepsMissingValueNull()throws Exception{
  ApiResponse response=service().handle(request("{\"snapshotId\":\"game-test-1\",\"gamePlayerIds\":[\""+A+"\",\""+B+"\"],\"attributeCodes\":[\"acceleration\"]}"),null);
  assertEquals(200,response.status);
  JsonNode values=new ObjectMapper().readTree(response.json).path("data").path("series").get(0).path("values");
  assertEquals(88,values.get(0).path("numericValue").asInt());assertTrue(values.get(1).path("numericValue").isNull());
  assertEquals("MISSING",values.get(1).path("quality").asText());
 }
 @Test public void comparisonRejectsMoreThanThree()throws Exception{
  try{service().handle(request("{\"snapshotId\":\"game-test-1\",\"gamePlayerIds\":[\"a\",\"b\",\"c\",\"d\"]}"),null);fail("accepted four");}
  catch(DomainException e){assertEquals("INVALID_INPUT",e.code);}
 }
 @Test public void comparisonRejectsUnknownEnum()throws Exception{
  try{service().handle(request("{\"snapshotId\":\"game-test-1\",\"gamePlayerIds\":[\""+A+"\",\""+B+"\"],\"attributeCodes\":[\"preferredfoot\"]}"),null);fail("decoded pending field");}
  catch(DomainException e){assertEquals("ATTRIBUTE_UNINTERPRETED",e.code);}
 }
 @Test public void realLinkNeverReturnsRevokedMatch()throws Exception{
  ApiRequest r=new ApiRequest();r.method="GET";r.path="/players/REAL:PL:PLAYER:7/game-links";r.query.put("mappingVersion","v1");r.requestId="test";
  ApiResponse result=service().handle(r,null);JsonNode items=new ObjectMapper().readTree(result.json).path("data").path("items");
  assertEquals(1,items.size());assertEquals(B,items.get(0).path("gamePlayerId").asText());
 }
 @Test public void marketBatchCopiesOnlyApprovedNumericToConfirmedReal()throws Exception{
  Map<String,Map<String,BigDecimal>> values=service().marketAttributes(SNAPSHOT,"qa-draft");
  assertEquals(new BigDecimal("88"),values.get(A).get("overallrating"));
  assertEquals(new BigDecimal("88"),values.get("REAL:PL:PLAYER:1").get("overallrating"));
  assertFalse(values.get(A).containsKey("preferredfoot"));
 }
 @Test public void marketNeverMapsAmbiguousGameIdentityToRealPlayer()throws Exception{
  GameServiceBean bean=new GameServiceBean();Field f=GameServiceBean.class.getDeclaredField("repo");f.setAccessible(true);
  f.set(bean,new FakeRepository(){@Override public List<PlayerIdentityMatch> confirmedForVersion(String version){
   PlayerIdentityMatch one=new PlayerIdentityMatch();one.gamePlayerId=A;one.realPlayerId="real1";one.status="CONFIRMED";one.mappingVersion=version;
   PlayerIdentityMatch two=new PlayerIdentityMatch();two.gamePlayerId=A;two.realPlayerId="real2";two.status="CONFIRMED";two.mappingVersion=version;
   return Arrays.asList(one,two);
  }});
  Map<String,Map<String,BigDecimal>> values=bean.marketAttributes(SNAPSHOT,"v");
  assertTrue(values.containsKey(A));assertFalse(values.containsKey("real1"));assertFalse(values.containsKey("real2"));
 }
 @Test public void publishedMappingVersionRejectsNewCandidate()throws Exception{
  ApiRequest r=new ApiRequest();r.method="POST";r.path="/admin/game/identity-matches";r.requestId="test";
  r.body="{\"gamePlayerId\":\""+A+"\",\"realPlayerId\":\"REAL:PL:PLAYER:1\",\"mappingVersion\":\"UNMATCHED_V1\"}";
  try{service().handle(r,new Actor("qa-admin","qa-admin","ADMIN",false));fail("wrote frozen version");}
  catch(DomainException e){assertEquals("VERSION_CONFLICT",e.code);}
 }
 @Test public void draftIdentityDoesNotLeakIntoPublishedStatus()throws Exception{
  Method method=GameServiceBean.class.getDeclaredMethod("matchStatus",String.class,String.class);method.setAccessible(true);
  GameServiceBean bean=service();
  assertEquals("UNMATCHED",method.invoke(bean,A,"UNMATCHED_V1"));
  assertEquals("CONFIRMED",method.invoke(bean,A,"qa-draft"));
 }
 @Test public void adminQueueFiltersMappingVersionBeforeLimit()throws Exception{
  ApiRequest r=new ApiRequest();r.method="GET";r.path="/admin/game/identity-matches";r.requestId="test";r.query.put("mappingVersion","qa-target");
  ApiResponse response=service().handle(r,new Actor("qa-admin","qa-admin","ADMIN",false));
  JsonNode data=new ObjectMapper().readTree(response.json).path("data");
  assertEquals(1,data.path("items").size());assertEquals(100,data.path("items").get(0).path("id").asInt());
  assertEquals("qa-target",data.path("mappingVersion").asText());
 }
}
