package cloud.football.service.game;

import cloud.football.contracts.ApiRequest;
import cloud.football.domain.DomainException;
import cloud.football.ingestion.game.GameFieldDictionary;
import cloud.football.persistence.game.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class GamePlayerDirectoryTest {
 private static final String SNAPSHOT="directory-snapshot",PREFIX="GAME:FC26:PLAYER:";
 private static class DirectoryRepository extends GameRepository {
  int numericReads,rosterReads,teamReads,playerReads,mappingReads;
  @Override public GameSnapshot snapshot(String id){GameSnapshot snapshot=new GameSnapshot();snapshot.snapshotId=SNAPSHOT;snapshot.status="READY";snapshot.dictionaryVersion=GameFieldDictionary.VERSION;return snapshot;}
  @Override public List<GamePlayerSnapshot> playerSnapshots(String id){playerReads++;List<GamePlayerSnapshot> out=new ArrayList<GamePlayerSnapshot>();String[] names={"Álvaro Núñez","Bruno","Alvaro Nunez","Missing"};for(int index=0;index<names.length;index++){GamePlayerSnapshot player=new GamePlayerSnapshot();player.gamePlayerId=PREFIX+(index+1);player.rawJson="{\"player_name\":\""+names[index]+"\"}";out.add(player);}return out;}
  @Override public List<GameRosterSnapshot> rosterSnapshots(String id){rosterReads++;List<GameRosterSnapshot> out=new ArrayList<GameRosterSnapshot>();int[] teams={2,1,1,3};for(int index=0;index<teams.length;index++){GameRosterSnapshot roster=new GameRosterSnapshot();roster.gamePlayerId=PREFIX+(index+1);roster.gameTeamId="TEAM:"+teams[index];out.add(roster);}return out;}
  @Override public List<GameTeamSnapshot> teamSnapshots(String id){teamReads++;List<GameTeamSnapshot> out=new ArrayList<GameTeamSnapshot>();String[] names={"Alpha","Zulu"};for(int index=0;index<names.length;index++){GameTeamSnapshot team=new GameTeamSnapshot();team.gameTeamId="TEAM:"+(index+1);team.rawJson="{\"teamname\":\""+names[index]+"\"}";out.add(team);}return out;}
  @Override public List<GameAttributeValue> numericValues(String id){numericReads++;List<GameAttributeValue> out=new ArrayList<GameAttributeValue>();String[] codes={"overallrating","acceleration","strength","potential","preferredfoot"};Integer[][] values={{80,90,75,88,1},{90,80,85,91,1},{90,90,70,95,1},{null,null,80,null,1}};for(int p=0;p<values.length;p++)for(int c=0;c<codes.length;c++)if(values[p][c]!=null){GameAttributeValue value=new GameAttributeValue();value.gamePlayerId=PREFIX+(p+1);value.definitionId=GameFieldDictionary.VERSION+":"+codes[c];value.numericValue=BigDecimal.valueOf(values[p][c]);out.add(value);}return out;}
  @Override public List<PlayerIdentityMatch> matchesForVersion(String version){mappingReads++;List<PlayerIdentityMatch> out=new ArrayList<PlayerIdentityMatch>();for(String status:Arrays.asList("CONFIRMED","CANDIDATE")){PlayerIdentityMatch match=new PlayerIdentityMatch();match.gamePlayerId=PREFIX+1;match.mappingVersion=version;match.status=status;out.add(match);}return out;}
  @Override public GameRosterSnapshot roster(String snapshot,String player){throw new AssertionError("directory must batch rosters");}
  @Override public GameAttributeValue value(String snapshot,String player,String definition){throw new AssertionError("directory must batch numeric values");}
  @Override public List<PlayerIdentityMatch> matches(String player){throw new AssertionError("directory must batch identity status");}
 }
 private static ApiRequest request(String... parameters){ApiRequest request=new ApiRequest();request.method="GET";request.path="/game/players";request.requestId="directory-test";request.query.put("snapshotId",SNAPSHOT);for(int index=0;index<parameters.length;index+=2)request.query.put(parameters[index],parameters[index+1]);return request;}
 private static JsonNode response(DirectoryRepository repo,String... parameters)throws Exception{GameServiceBean service=new GameServiceBean();Field field=GameServiceBean.class.getDeclaredField("repo");field.setAccessible(true);field.set(service,repo);return new ObjectMapper().readTree(service.handle(request(parameters),null).json).path("data");}
 private static String id(JsonNode data,int index){return data.path("items").get(index).path("gamePlayerId").asText();}
 @Test public void andRangesApplyBeforeGlobalSortAndPagination()throws Exception{
  DirectoryRepository repo=new DirectoryRepository();String ranges="[{\"code\":\"acceleration\",\"min\":85,\"max\":95},{\"code\":\"strength\",\"min\":70,\"max\":80}]";
  JsonNode first=response(repo,"ranges",ranges,"sortBy","overallrating","sortDirection","desc","pageSize","1");
  JsonNode second=response(repo,"ranges",ranges,"sortBy","overallrating","sortDirection","desc","pageSize","1","page","2");
  assertEquals(2,first.path("total").asInt());assertEquals(PREFIX+3,id(first,0));assertEquals(PREFIX+1,id(second,0));
  assertEquals(2,repo.playerReads);assertEquals(2,repo.numericReads);assertEquals(2,repo.rosterReads);assertEquals(2,repo.teamReads);
 }
 @Test public void searchIsAccentCaseAndTokenOrderInsensitive()throws Exception{
  JsonNode data=response(new DirectoryRepository(),"q","  NUNEZ   alVARo ");assertEquals(2,data.path("total").asInt());assertEquals(PREFIX+1,id(data,0));assertEquals(PREFIX+3,id(data,1));
 }
 @Test public void legacyAliasesRemainCompatibleAndNumericAttributesExcludePendingFields()throws Exception{
  JsonNode data=response(new DirectoryRepository(),"keyword","nunez","gameTeamId","TEAM:2","minOverall","80","maxOverall","80","minPotential","88","maxPotential","88");
  assertEquals(1,data.path("total").asInt());assertEquals("Zulu",data.path("items").get(0).path("gameTeamName").asText());
  assertEquals(90,data.path("items").get(0).path("numericAttributes").path("acceleration").asInt());assertFalse(data.path("items").get(0).path("numericAttributes").has("preferredfoot"));
  JsonNode filtered=response(new DirectoryRepository(),"attributeCode","acceleration","minValue","80","maxValue","80");assertEquals(PREFIX+2,id(filtered,0));
 }
 @Test public void numericSortKeepsMissingLastInBothDirectionsAndIdsBreakTies()throws Exception{
  JsonNode descending=response(new DirectoryRepository(),"sortBy","overallrating","sortDirection","desc");assertEquals(PREFIX+2,id(descending,0));assertEquals(PREFIX+3,id(descending,1));assertEquals(PREFIX+4,id(descending,3));
  JsonNode ascending=response(new DirectoryRepository(),"sortBy","overallrating");assertEquals(PREFIX+1,id(ascending,0));assertEquals(PREFIX+4,id(ascending,3));
 }
 @Test public void teamSortUsesDisplayNameAndKeepsMissingLast()throws Exception{
  JsonNode ascending=response(new DirectoryRepository(),"sortBy","team");assertEquals(PREFIX+2,id(ascending,0));assertEquals(PREFIX+3,id(ascending,1));assertEquals(PREFIX+4,id(ascending,3));
  JsonNode descending=response(new DirectoryRepository(),"sortBy","team","sortDirection","desc");assertEquals(PREFIX+1,id(descending,0));assertEquals(PREFIX+4,id(descending,3));
 }
 @Test public void missingValueDoesNotMatchZeroToHundredAndEmptyPagePreservesTotal()throws Exception{
  JsonNode data=response(new DirectoryRepository(),"ranges","[{\"code\":\"overallrating\",\"min\":0,\"max\":100}]","page","10");assertEquals(3,data.path("total").asInt());assertEquals(0,data.path("items").size());
 }
 @Test public void mappingVersionUsesOneBatchAndConfirmedWins()throws Exception{
  DirectoryRepository repo=new DirectoryRepository();JsonNode data=response(repo,"mappingVersion","current");assertEquals(1,repo.mappingReads);assertEquals("CONFIRMED",data.path("items").get(0).path("matchStatus").asText());assertEquals("UNMATCHED",data.path("items").get(1).path("matchStatus").asText());
 }
 @Test public void positionsComeFromSameSnapshotAndFilterBeforePagination()throws Exception{
  DirectoryRepository repo=new DirectoryRepository(){
   @Override public GameSnapshot snapshot(String id){GameSnapshot s=super.snapshot(id);s.product="FC26";return s;}
   @Override public List<GamePlayerSnapshot> playerSnapshots(String id){List<GamePlayerSnapshot> rows=super.playerSnapshots(id);rows.get(0).rawJson="{\"player_name\":\"Alpha\",\"preferredposition1\":\"3\",\"preferredposition2\":\"7\"}";rows.get(1).rawJson="{\"player_name\":\"Keeper\",\"preferredposition1\":\"0\"}";return rows;}
  };
  JsonNode data=response(repo,"position","LB","pageSize","1");assertEquals(1,data.path("total").asInt());JsonNode p=data.path("items").get(0);assertEquals("RB",p.path("primaryPosition").asText());assertEquals("LB",p.path("secondaryPositions").get(0).asText());assertEquals("GAME_FC26",p.path("positionOrigin").asText());assertEquals(1,response(repo,"position","GK").path("total").asInt());assertEquals(2,response(repo,"position","UNKNOWN").path("total").asInt());assertEquals(0,response(repo,"position","CB").path("total").asInt());
 }
 @Test public void invalidRangesAndUninterpretedFieldsAreRejectedBeforeDataQueries()throws Exception{
  String[] invalid={"broken","null","{}","[{}]","[{\"code\":\"acceleration\",\"min\":0}]","[{\"code\":\"acceleration\",\"min\":\"0\",\"max\":100}]","[{\"code\":\"acceleration\",\"min\":-1,\"max\":100}]","[{\"code\":\"acceleration\",\"min\":90,\"max\":80}]","[{\"code\":\"acceleration\",\"min\":0,\"max\":101}]"};
  for(String ranges:invalid){DirectoryRepository repo=new DirectoryRepository();try{response(repo,"ranges",ranges);fail("accepted "+ranges);}catch(DomainException expected){assertEquals("INVALID_INPUT",expected.code);}assertEquals(0,repo.numericReads);}
  for(String field:Arrays.asList("preferredfoot","unknown"))try{response(new DirectoryRepository(),"sortBy",field);fail("accepted field "+field);}catch(DomainException expected){assertEquals("ATTRIBUTE_UNINTERPRETED",expected.code);}
  try{response(new DirectoryRepository(),"ranges","[{\"code\":\"preferredfoot\",\"min\":0,\"max\":100}]");fail("accepted pending enum");}catch(DomainException expected){assertEquals("ATTRIBUTE_UNINTERPRETED",expected.code);}
  try{response(new DirectoryRepository(),"sortDirection","sideways");fail("accepted direction");}catch(DomainException expected){assertEquals("INVALID_INPUT",expected.code);}
 }
}
