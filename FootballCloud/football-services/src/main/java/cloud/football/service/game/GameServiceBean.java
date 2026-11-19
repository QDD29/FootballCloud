// 用途：提供 FC26 快照、属性筛选和球员能力对比。
package cloud.football.service.game;

import cloud.football.contracts.Actor;
import cloud.football.contracts.ApiRequest;
import cloud.football.contracts.ApiResponse;
import cloud.football.domain.DomainException;
import cloud.football.ingestion.game.Fc26SnapshotImporter;
import cloud.football.ingestion.game.GameFieldDictionary;
import cloud.football.ingestion.game.GamePositionDictionary;
import cloud.football.ingestion.game.GameImportData;
import cloud.football.persistence.game.*;
import cloud.football.service.catalog.CatalogServiceBean;
import cloud.football.service.support.DomainEndpoint;
import cloud.football.service.support.Json;
import cloud.football.service.support.Requests;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.ejb.EJB;
import javax.ejb.LocalBean;
import javax.ejb.Stateless;

@Stateless @LocalBean
public class GameServiceBean implements DomainEndpoint {
 @EJB private GameRepository repo;
 @EJB private CatalogServiceBean catalog;
 private static final List<String> RADAR=Arrays.asList("acceleration","finishing","shortpassing","dribbling","standingtackle","stamina");
 private static final String DEF_PREFIX=GameFieldDictionary.VERSION+":";
 private static final String PLAYER_PREFIX="GAME:FC26:PLAYER:";
 private static final String TEAM_PREFIX="GAME:FC26:TEAM:";

 public static String playerId(String raw){return PLAYER_PREFIX+raw;}
 public static String teamId(String raw){return TEAM_PREFIX+raw;}
 public BigDecimal approvedAttribute(String snapshotId,String gamePlayerId,String rawCode){
  requiredSnapshot(snapshotId);
  if(!GameFieldDictionary.approved().containsKey(rawCode))throw new DomainException("ATTRIBUTE_UNINTERPRETED","属性尚未解释: "+rawCode);
  if(repo.playerSnapshot(snapshotId,gamePlayerId)==null)return null;
  GameAttributeValue value=repo.value(snapshotId,gamePlayerId,DEF_PREFIX+rawCode);
  return value==null?null:value.numericValue;
 }
 public BigDecimal approvedAttributeForReal(String snapshotId,String realPlayerId,String mappingVersion,String rawCode){
  if(mappingVersion==null||mappingVersion.isEmpty())throw new DomainException("INVALID_INPUT","mappingVersion必填");
  if(!GameFieldDictionary.approved().containsKey(rawCode))throw new DomainException("ATTRIBUTE_UNINTERPRETED","属性尚未解释: "+rawCode);
  for(PlayerIdentityMatch match:repo.confirmedByReal(realPlayerId,mappingVersion))if("CONFIRMED".equals(match.status))
   return approvedAttribute(snapshotId,match.gamePlayerId,rawCode);
  return null;
 }
 public Map<String,String> confirmedRealPlayerLinks(String mappingVersion){
  Map<String,String> out=new HashMap<String,String>();Set<String> ambiguous=new HashSet<String>();Map<String,Set<String>> reverse=new HashMap<String,Set<String>>();
  for(PlayerIdentityMatch m:repo.confirmedForVersion(mappingVersion)){if(!"CONFIRMED".equals(m.status)||!mappingVersion.equals(m.mappingVersion))continue;if(out.containsKey(m.gamePlayerId)&&!out.get(m.gamePlayerId).equals(m.realPlayerId))ambiguous.add(m.gamePlayerId);else out.put(m.gamePlayerId,m.realPlayerId);Set<String> games=reverse.get(m.realPlayerId);if(games==null){games=new HashSet<String>();reverse.put(m.realPlayerId,games);}games.add(m.gamePlayerId);}
  for(Set<String> games:reverse.values())if(games.size()>1)ambiguous.addAll(games);for(String id:ambiguous)out.remove(id);return out;
 }
 public Map<String,Map<String,BigDecimal>> marketAttributes(String snapshotId,String mappingVersion){
  requiredSnapshot(snapshotId);
  if(mappingVersion==null||mappingVersion.isEmpty())throw new DomainException("INVALID_INPUT","mappingVersion必填");
  Map<String,Map<String,BigDecimal>> out=new HashMap<String,Map<String,BigDecimal>>();
  for(GameAttributeValue value:repo.numericValues(snapshotId)){
   if(!value.definitionId.startsWith(DEF_PREFIX))continue;
   String code=value.definitionId.substring(DEF_PREFIX.length());
   if(!GameFieldDictionary.approved().containsKey(code))continue;
   Map<String,BigDecimal> attributes=out.get(value.gamePlayerId);
   if(attributes==null){attributes=new HashMap<String,BigDecimal>();out.put(value.gamePlayerId,attributes);}
   attributes.put(code,value.numericValue);
  }
  for(Map.Entry<String,String> match:confirmedRealPlayerLinks(mappingVersion).entrySet()){ Map<String,BigDecimal> attributes=out.get(match.getKey()); if(attributes!=null)out.put(match.getValue(),new HashMap<String,BigDecimal>(attributes)); }
  return out;
 }
 public Map<String,GamePositionDictionary.Profile> marketPositions(String snapshotId){
  GameSnapshot s=requiredSnapshot(snapshotId);Map<String,GamePositionDictionary.Profile> out=new HashMap<String,GamePositionDictionary.Profile>();
  for(GamePlayerSnapshot p:repo.playerSnapshots(snapshotId))out.put(p.gamePlayerId,GamePositionDictionary.decode(s.product,s.dictionaryVersion,raw(p)));
  return out;
 }
 /** Raw FC contractvaliduntil has year precision only, never an invented expiry date. */
 public Map<String,cloud.football.ingestion.game.GameBioDictionary.Profile> marketBiographies(String snapshotId,String mappingVersion){
  GameSnapshot s=requiredSnapshot(snapshotId);Map<String,cloud.football.ingestion.game.GameBioDictionary.Profile> out=new HashMap<>();
  for(GamePlayerSnapshot p:repo.playerSnapshots(snapshotId))out.put(p.gamePlayerId,cloud.football.ingestion.game.GameBioDictionary.decode(s.product,s.dictionaryVersion,raw(p)));
  Set<String> seen=new HashSet<>(),ambiguous=new HashSet<>();for(PlayerIdentityMatch m:repo.confirmedForVersion(mappingVersion))if(out.containsKey(m.gamePlayerId)){if(!seen.add(m.realPlayerId)){ambiguous.add(m.realPlayerId);out.remove(m.realPlayerId);}else if(!ambiguous.contains(m.realPlayerId))out.put(m.realPlayerId,out.get(m.gamePlayerId));}
  return out;
 }
 public Map<String,Integer> marketContractYears(String snapshotId){GameSnapshot s=requiredSnapshot(snapshotId);Map<String,Integer> out=new HashMap<String,Integer>();if(!"FC26".equals(s.product)||!GameFieldDictionary.VERSION.equals(s.dictionaryVersion))return out;for(GamePlayerSnapshot p:repo.playerSnapshots(snapshotId)){Integer year=contractYear(raw(p).get("contractvaliduntil"));if(year!=null)out.put(p.gamePlayerId,year);}return out;}
 static Integer contractYear(String value){if(value==null||!value.matches("[0-9]{4}"))return null;int year=Integer.parseInt(value);return year>=1900&&year<=2200?year:null;}
 private static Map<String,Object> positionMap(GamePositionDictionary.Profile p){return Json.map("primaryPosition",p.primary,"secondaryPositions",p.secondary,"positions",p.positions,"position",p.display(),"positionOrigin",p.positions.isEmpty()?"UNKNOWN":"GAME_FC26","positionComplete",p.complete,"unresolvedPositionCodes",p.unresolved,"positionDictionary",GamePositionDictionary.VERSION,"positionEvidence",GamePositionDictionary.EVIDENCE);}
 public boolean exists(String snapshotId,String gamePlayerId){GameSnapshot s=snapshotId==null?null:repo.snapshot(snapshotId);return s!=null&&"READY".equals(s.status)&&repo.playerSnapshot(snapshotId,gamePlayerId)!=null;}
 public List<Map<String,Object>> simulationPlayers(String snapshotId){
  requiredSnapshot(snapshotId);List<Map<String,Object>> out=new ArrayList<Map<String,Object>>();
  for(GamePlayerSnapshot p:repo.playerSnapshots(snapshotId)){GameRosterSnapshot r=repo.roster(snapshotId,p.gamePlayerId);
   String name=raw(p).get("player_name"),team=r==null?null:r.gameTeamId;
   out.add(Json.map("id",p.gamePlayerId,"displayName",name,"teamId",team,"gamePlayerId",p.gamePlayerId,"name",name,"gameTeamId",team,"originType","GAME","snapshotId",snapshotId));}
  return out;
 }
 public List<Map<String,Object>> simulationTeams(String snapshotId){
  requiredSnapshot(snapshotId);List<Map<String,Object>> out=new ArrayList<Map<String,Object>>();
  for(GameTeamSnapshot t:repo.teamSnapshots(snapshotId)){
   try{String name=Json.MAPPER.readTree(t.rawJson).path("teamname").asText();
    out.add(Json.map("id",t.gameTeamId,"gameTeamId",t.gameTeamId,"name",name,"originType","GAME","snapshotId",snapshotId));}
   catch(Exception e){throw new IllegalStateException("stored game team row invalid",e);}
  }
  return out;
 }

 /** Called by the trusted Import component with a validated local artifact path. */
 public Map<String,Object> importZip(Path zip,String snapshotId,String packageHash){
  try{if(zip==null||Files.size(zip)>100L*1024*1024)throw new DomainException("SOURCE_LIMIT","FC ZIP不存在或过大");}
  catch(java.io.IOException e){throw new DomainException("SOURCE_IO","FC ZIP不可读取");}
  if(!sha256(zip).equalsIgnoreCase(packageHash))throw new DomainException("DATASET_INVALID","包SHA-256不匹配");
  GameSnapshot existing=repo.snapshot(snapshotId);
  if(existing!=null){
   if(!existing.packageHash.equalsIgnoreCase(packageHash))throw new DomainException("VERSION_CONFLICT","快照ID已绑定不同包");
   return snapshotMap(existing);
  }
  GameImportData source=new Fc26SnapshotImporter().importZip(zip,snapshotId,packageHash);
  GameSnapshot snapshot=new GameSnapshot();snapshot.snapshotId=snapshotId;snapshot.packageHash=packageHash;
  snapshot.product="FC26";snapshot.gameDate=source.gameDate;snapshot.exportBatch=source.exportBatch;
  snapshot.gameBuild=null;snapshot.dictionaryVersion=GameFieldDictionary.VERSION;
  snapshot.importedAt=Instant.now().toString();snapshot.playerCount=source.players.size();snapshot.teamCount=source.teams.size();snapshot.status="IMPORTING";
  repo.save(snapshot);
  for(int i=0;i<source.teams.size();i++){
   Map<String,String> row=source.teams.get(i);String id=teamId(row.get("teamid"));
   if(repo.team(id)==null){GameTeam t=new GameTeam();t.gameTeamId=id;t.sourceTeamId=row.get("teamid");t.name=row.get("teamname");repo.save(t);}
   GameTeamSnapshot raw=new GameTeamSnapshot();raw.snapshotId=snapshotId;raw.gameTeamId=id;raw.rawJson=Json.stringify(row);raw.sourcePath=source.teamPath;raw.sourceRowNumber=i+2;repo.save(raw);
  }
  List<String> columns=new ArrayList<String>(source.players.get(0).keySet());
  for(String code:columns){
   String id=DEF_PREFIX+code;
   if(repo.definition(id)==null){
    GameFieldDictionary.Definition approved=GameFieldDictionary.approved().get(code);
    GameAttributeDefinition d=new GameAttributeDefinition();d.definitionId=id;d.dictionaryVersion=GameFieldDictionary.VERSION;d.rawCode=code;
    d.displayName=approved==null?code:approved.label;d.attributeGroup=approved==null?"Uninterpreted":approved.group;
    d.valueType=approved==null?"RAW":"INTEGER";d.unit=approved==null?null:"game rating";
    d.appliesTo="GAME_PLAYER";d.interpretationStatus=approved==null?"PENDING":"APPROVED";
    d.interpretationEvidence=approved==null?null:"Handoff 07 FC26 direct numeric field whitelist; verified G1 column";repo.save(d);
   }
  }
  for(int i=0;i<source.players.size();i++){
   Map<String,String> row=source.players.get(i);String id=playerId(row.get("playerid"));
   if(repo.player(id)==null){GamePlayer p=new GamePlayer();p.gamePlayerId=id;p.sourcePlayerId=row.get("playerid");p.name=row.get("player_name");repo.save(p);}
   GamePlayerSnapshot raw=new GamePlayerSnapshot();raw.snapshotId=snapshotId;raw.gamePlayerId=id;raw.rawJson=Json.stringify(row);raw.sourcePath=source.playerPath;raw.sourceRowNumber=i+2;repo.save(raw);
   for(String code:columns){
    String value=row.get(code);GameAttributeValue v=new GameAttributeValue();v.snapshotId=snapshotId;v.gamePlayerId=id;v.definitionId=DEF_PREFIX+code;
    v.rawValue=value;v.sourcePath=source.playerPath;v.sourceRowNumber=i+2;v.ruleVersion=GameFieldDictionary.VERSION;
    if(value==null||value.isEmpty())v.quality="MISSING";
    else if(GameFieldDictionary.approved().containsKey(code)){
     if(!value.matches("[+-]?\\d+"))throw new DomainException("DATASET_INVALID","已审定数值字段非整数: "+code+" row "+(i+2));
     v.numericValue=new BigDecimal(value);v.quality="PRESENT";
    }else v.quality="UNINTERPRETED";
    repo.save(v);
   }
   if((i+1)%100==0)repo.flush();
  }
  for(int i=0;i<source.roster.size();i++){
   Map<String,String> row=source.roster.get(i);GameRosterSnapshot roster=new GameRosterSnapshot();
   roster.snapshotId=snapshotId;roster.gamePlayerId=playerId(row.get("playerid"));roster.gameTeamId=teamId(row.get("teamid"));
   roster.gameDate=row.get("game_date");roster.rawJson=Json.stringify(row);roster.sourcePath=source.rosterPath;roster.sourceRowNumber=i+2;repo.save(roster);
  }
  snapshot.status="READY";repo.flush();return snapshotMap(snapshot);
 }

 @Override public ApiResponse handle(ApiRequest request,Actor actor){
  String path=request.path==null?"":request.path;
  if(path.equals("/game/snapshots")){Requests.method(request,"GET");return snapshots(request);}
  if(path.equals("/game/attribute-definitions")||path.equals("/game/definitions")){Requests.method(request,"GET");return definitions(request);}
  if(path.equals("/game/teams")){Requests.method(request,"GET");return teams(request);}
  if(path.equals("/game/players")){Requests.method(request,"GET");return players(request);}
  if(path.equals("/game/player-comparisons")||path.equals("/game/compare")){Requests.method(request,"POST");return compare(request);}
  if(path.startsWith("/game/players/")&&path.endsWith("/attributes")){Requests.method(request,"GET");String id=path.substring("/game/players/".length(),path.length()-"/attributes".length());return attributes(request,id);}
  if(path.startsWith("/game/players/")){Requests.method(request,"GET");return attributes(request,path.substring("/game/players/".length()));}
  if(path.startsWith("/players/")&&path.endsWith("/game-links")){Requests.method(request,"GET");return gameLinks(request,path.substring("/players/".length(),path.length()-"/game-links".length()));}
  if(path.equals("/admin/game/identity-matches")){Requests.maintainer(actor);if("GET".equals(request.method))return listMatches(request);Requests.method(request,"POST");return createMatch(request,actor);}
  if(path.matches("/admin/game/identity-matches/[0-9]+/(confirm|reject|revoke)")){Requests.method(request,"POST");Requests.maintainer(actor);return reviewMatch(request,actor,path);}
  throw new DomainException("NOT_FOUND","游戏接口不存在");
 }

 private static String sha256(Path path){
  try(InputStream in=Files.newInputStream(path)){
   MessageDigest d=MessageDigest.getInstance("SHA-256");byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1)d.update(buf,0,n);
   StringBuilder s=new StringBuilder();for(byte b:d.digest())s.append(String.format("%02x",b&255));return s.toString();
  }catch(Exception e){throw new DomainException("SOURCE_IO","无法计算游戏包SHA-256");}
 }
 private GameSnapshot requiredSnapshot(String id){if(id==null||id.trim().isEmpty())throw new DomainException("INVALID_INPUT","snapshotId必填");GameSnapshot s=repo.snapshot(id);if(s==null||!"READY".equals(s.status))throw new DomainException("NOT_FOUND","游戏快照不存在或未就绪");return s;}
 private GameSnapshot requiredSnapshot(ApiRequest r){return requiredSnapshot(r.parameter("snapshotId"));}
 private Map<String,Object> snapshotMap(GameSnapshot s){return Json.map("snapshotId",s.snapshotId,"product",s.product,"gameDate",s.gameDate,"exportBatch",s.exportBatch,"gameBuild",s.gameBuild,"dictionaryVersion",s.dictionaryVersion,"packageHash",s.packageHash,"playerCount",s.playerCount,"teamCount",s.teamCount,"status",s.status);}
 private ApiResponse snapshots(ApiRequest r){List<Object> out=new ArrayList<Object>();for(GameSnapshot s:repo.snapshots())if("READY".equals(s.status))out.add(snapshotMap(s));return Json.ok(r,Json.map("items",out));}
 private ApiResponse definitions(ApiRequest r){GameSnapshot s=requiredSnapshot(r);String group=r.parameter("group");List<Object> out=new ArrayList<Object>();for(GameAttributeDefinition d:repo.definitions(s.dictionaryVersion))if(group==null||group.equals(d.attributeGroup))out.add(definitionMap(d));return Json.ok(r,Json.map("items",out,"snapshotId",s.snapshotId),Json.map("snapshotId",s.snapshotId,"dictionaryVersion",s.dictionaryVersion),Collections.emptyList());}
 private ApiResponse teams(ApiRequest r){GameSnapshot s=requiredSnapshot(r);List<Object> out=new ArrayList<Object>();
  for(GameTeamSnapshot t:repo.teamSnapshots(s.snapshotId)){
   try{out.add(Json.map("gameTeamId",t.gameTeamId,"name",Json.MAPPER.readTree(t.rawJson).path("teamname").asText(),"sourcePath",t.sourcePath,"sourceRowNumber",t.sourceRowNumber));}
   catch(Exception e){throw new IllegalStateException("stored game team row invalid",e);}
  }
  return Json.ok(r,Json.map("items",out,"snapshotId",s.snapshotId),Json.map("snapshotId",s.snapshotId),Collections.emptyList());
 }
 private Map<String,Object> definitionMap(GameAttributeDefinition d){return Json.map("rawCode",d.rawCode,"label",d.displayName,"group",d.attributeGroup,"valueType",d.valueType,"unit",d.unit,"appliesTo",d.appliesTo,"interpretationStatus",d.interpretationStatus,"interpretationEvidence",d.interpretationEvidence,"dictionaryVersion",d.dictionaryVersion);}
 private Map<String,String> raw(GamePlayerSnapshot p){try{return Json.MAPPER.readValue(p.rawJson,Json.MAPPER.getTypeFactory().constructMapType(LinkedHashMap.class,String.class,String.class));}catch(Exception e){throw new IllegalStateException("stored game row invalid",e);}}
 private ApiResponse players(ApiRequest r){
  GameSnapshot s=requiredSnapshot(r);int page=Requests.page(r),size=Requests.size(r);
  GamePlayerQuery query=new GamePlayerQuery(r);
  Map<String,Map<String,BigDecimal>> attributes=new HashMap<String,Map<String,BigDecimal>>();
  for(GameAttributeValue value:repo.numericValues(s.snapshotId)){
   if(!value.definitionId.startsWith(DEF_PREFIX))continue;
   String code=value.definitionId.substring(DEF_PREFIX.length());
   if(!GameFieldDictionary.approved().containsKey(code))continue;
   Map<String,BigDecimal> values=attributes.get(value.gamePlayerId);
   if(values==null){values=new LinkedHashMap<String,BigDecimal>();attributes.put(value.gamePlayerId,values);}
   values.put(code,value.numericValue);
  }
  Map<String,String> teams=new HashMap<String,String>();
  for(GameTeamSnapshot team:repo.teamSnapshots(s.snapshotId)){
   try{teams.put(team.gameTeamId,Json.MAPPER.readTree(team.rawJson).path("teamname").asText(null));}
   catch(Exception e){throw new IllegalStateException("stored game team row invalid",e);}
  }
  Map<String,GameRosterSnapshot> rosters=new HashMap<String,GameRosterSnapshot>();
  for(GameRosterSnapshot roster:repo.rosterSnapshots(s.snapshotId))rosters.put(roster.gamePlayerId,roster);
  Map<String,String> statuses=new HashMap<String,String>();
  String mappingVersion=r.parameter("mappingVersion");
  if(mappingVersion!=null)for(PlayerIdentityMatch match:repo.matchesForVersion(mappingVersion)){
   if("CONFIRMED".equals(match.status)||!statuses.containsKey(match.gamePlayerId))statuses.put(match.gamePlayerId,match.status);
  }
  List<GamePlayerQuery.Entry> selected=new ArrayList<GamePlayerQuery.Entry>();
  for(GamePlayerSnapshot player:repo.playerSnapshots(s.snapshotId)){
   GameRosterSnapshot roster=rosters.get(player.gamePlayerId);
   if(roster==null)throw new IllegalStateException("roster missing for "+player.gamePlayerId);
   Map<String,BigDecimal> values=attributes.get(player.gamePlayerId);
   if(values==null)values=Collections.emptyMap();
   Map<String,String> source=raw(player);
   GamePlayerQuery.Entry entry=new GamePlayerQuery.Entry(player.gamePlayerId,source.get("player_name"),roster.gameTeamId,teams.get(roster.gameTeamId),values,GamePositionDictionary.decode(s.product,s.dictionaryVersion,source));
   if(query.matches(entry))selected.add(entry);
  }
  Collections.sort(selected,query.comparator());
  List<Object> items=new ArrayList<Object>();int total=selected.size(),start=(page-1)*size;
  for(int index=start;index<total&&items.size()<size;index++){
   GamePlayerQuery.Entry entry=selected.get(index);String status=statuses.get(entry.id);
   Map<String,Object> item=Json.map("gamePlayerId",entry.id,"name",entry.name,"gameTeamId",entry.teamId,"gameTeamName",entry.teamName,"overallrating",entry.attributes.get("overallrating"),"potential",entry.attributes.get("potential"),"numericAttributes",entry.attributes,"matchStatus",status==null?"UNMATCHED":status,"snapshotId",s.snapshotId);item.putAll(positionMap(entry.positions));items.add(item);
  }
  return Json.ok(r,Json.map("items",items,"page",page,"pageSize",size,"total",total,"sortBy",query.sortBy,"sortDirection",query.sortDirection),Json.map("snapshotId",s.snapshotId,"dictionaryVersion",s.dictionaryVersion),Collections.emptyList());
 }
 private String matchStatus(String id,String mappingVersion){if(mappingVersion==null)return "UNMATCHED";for(PlayerIdentityMatch m:repo.matches(id))if(mappingVersion.equals(m.mappingVersion)&&"CONFIRMED".equals(m.status))return "CONFIRMED";for(PlayerIdentityMatch m:repo.matches(id))if(mappingVersion.equals(m.mappingVersion)&&"CANDIDATE".equals(m.status))return "CANDIDATE";return "UNMATCHED";}
 private ApiResponse attributes(ApiRequest r,String id){
  GameSnapshot s=requiredSnapshot(r);if(!id.startsWith(PLAYER_PREFIX))throw new DomainException("NOT_FOUND","游戏球员ID无效");
  GamePlayerSnapshot p=repo.playerSnapshot(s.snapshotId,id);if(p==null)throw new DomainException("NOT_FOUND","游戏球员不存在于该快照");
  String group=r.parameter("group");Map<String,GameAttributeDefinition> definitions=new HashMap<String,GameAttributeDefinition>();for(GameAttributeDefinition d:repo.definitions(s.dictionaryVersion))definitions.put(d.definitionId,d);
  List<Object> values=new ArrayList<Object>();for(GameAttributeValue v:repo.values(s.snapshotId,id)){
   GameAttributeDefinition d=definitions.get(v.definitionId);if(d==null)throw new IllegalStateException("missing game definition");
   if(group!=null&&!group.equals(d.attributeGroup))continue;
   values.add(valueMap(v,d));
  }
  GameRosterSnapshot roster=repo.roster(s.snapshotId,id);Map<String,String> source=raw(p);
  Map<String,Object> data=Json.map("gamePlayerId",id,"name",source.get("player_name"),"snapshotId",s.snapshotId,"gameDate",s.gameDate,"exportBatch",s.exportBatch,"gameTeamId",roster==null?null:roster.gameTeamId,"matchStatus",matchStatus(id,r.parameter("mappingVersion")),"attributes",values,"radarCodes",RADAR);data.putAll(positionMap(GamePositionDictionary.decode(s.product,s.dictionaryVersion,source)));
  return Json.ok(r,data,Json.map("snapshotId",s.snapshotId,"dictionaryVersion",s.dictionaryVersion),Collections.emptyList());
 }
 private Map<String,Object> valueMap(GameAttributeValue v,GameAttributeDefinition d){return Json.map("rawCode",d.rawCode,"label",d.displayName,"group",d.attributeGroup,"rawValue",v.rawValue,"numericValue",v.numericValue,"interpretationStatus",d.interpretationStatus,"quality",v.quality,"sourcePath",v.sourcePath,"sourceRowNumber",v.sourceRowNumber,"dictionaryVersion",d.dictionaryVersion);}
 private ApiResponse compare(ApiRequest r){
  JsonNode body=Json.body(r);String snapshotId=Requests.text(body,"snapshotId");GameSnapshot s=requiredSnapshot(snapshotId);
  JsonNode ids=body.get("gamePlayerIds");if(ids==null||!ids.isArray()||ids.size()<2||ids.size()>3)throw new DomainException("INVALID_INPUT","比较须选2至3名球员");
  List<String> playerIds=new ArrayList<String>();Set<String> unique=new HashSet<String>();List<Object> players=new ArrayList<Object>();
  for(JsonNode id:ids){if(!id.isTextual()||!unique.add(id.asText()))throw new DomainException("INVALID_INPUT","比较球员ID重复或无效");String pid=id.asText();GamePlayerSnapshot raw=repo.playerSnapshot(s.snapshotId,pid);if(raw==null)throw new DomainException("NOT_FOUND","游戏球员不在同一快照");playerIds.add(pid);GameRosterSnapshot roster=repo.roster(s.snapshotId,pid);players.add(Json.map("gamePlayerId",pid,"name",raw(raw).get("player_name"),"gameTeamId",roster==null?null:roster.gameTeamId));}
  JsonNode requested=body.get("attributeCodes");List<String> codes=new ArrayList<String>();
  if(requested==null||requested.isNull())codes.addAll(RADAR);
  else {if(!requested.isArray()||requested.size()==0||requested.size()>40)throw new DomainException("INVALID_INPUT","属性代码数量无效");for(JsonNode n:requested){if(!n.isTextual()||codes.contains(n.asText()))throw new DomainException("INVALID_INPUT","属性代码重复或无效");codes.add(n.asText());}}
  List<Object> series=new ArrayList<Object>();for(String code:codes){
   GameAttributeDefinition d=repo.definition(DEF_PREFIX+code);
   if(d==null||!"APPROVED".equals(d.interpretationStatus))throw new DomainException("ATTRIBUTE_UNINTERPRETED","属性尚未解释: "+code);
   List<Object> aligned=new ArrayList<Object>();for(String id:playerIds){GameAttributeValue v=repo.value(s.snapshotId,id,d.definitionId);aligned.add(Json.map("gamePlayerId",id,"rawValue",v==null?null:v.rawValue,"numericValue",v==null?null:v.numericValue,"quality",v==null?"MISSING":v.quality));}
   series.add(Json.map("rawCode",code,"label",d.displayName,"group",d.attributeGroup,"values",aligned));
  }
  return Json.ok(r,Json.map("snapshotId",s.snapshotId,"dictionaryVersion",s.dictionaryVersion,"players",players,"series",series),Json.map("snapshotId",s.snapshotId),Collections.emptyList());
 }
 private ApiResponse gameLinks(ApiRequest r,String realId){
  String mappingVersion=r.parameter("mappingVersion");if(mappingVersion==null||mappingVersion.isEmpty())throw new DomainException("INVALID_INPUT","mappingVersion必填");
  if(!realId.startsWith("REAL:PL:PLAYER:"))throw new DomainException("NOT_FOUND","现实球员ID无效");
  List<Object> links=new ArrayList<Object>();for(PlayerIdentityMatch m:repo.confirmedByReal(realId,mappingVersion))if("CONFIRMED".equals(m.status))links.add(Json.map("gamePlayerId",m.gamePlayerId,"realPlayerId",m.realPlayerId,"status",m.status,"mappingVersion",m.mappingVersion,"evidence",m.evidence));
  return Json.ok(r,Json.map("items",links,"realPlayerId",realId,"mappingVersion",mappingVersion));
 }
 private ApiResponse listMatches(ApiRequest r){
  String status=r.parameter("status");if(status==null||status.isEmpty())status="CANDIDATE";
  if(!Arrays.asList("CANDIDATE","CONFIRMED","REJECTED","REVOKED","ALL").contains(status))throw new DomainException("INVALID_INPUT","匹配状态无效");
  String mappingVersion=r.parameter("mappingVersion");
  if(mappingVersion!=null&&(mappingVersion.isEmpty()||!mappingVersion.equals(mappingVersion.trim())||mappingVersion.length()>100))throw new DomainException("INVALID_INPUT","映射版本无效");
  List<Object> items=new ArrayList<Object>();for(PlayerIdentityMatch match:repo.identityMatches(status,mappingVersion))items.add(matchMap(match));
  return Json.ok(r,Json.map("items",items,"status",status,"mappingVersion",mappingVersion,"limit",100));
 }
 private void ensureUnfrozen(String mappingVersion){
  if(repo.mappingVersionFrozen(mappingVersion))throw new DomainException("VERSION_CONFLICT","身份映射版本已被发布或情景引用，不可变更");
 }
 private ApiResponse createMatch(ApiRequest r,Actor actor){
  JsonNode body=Json.body(r);String gameId=Requests.text(body,"gamePlayerId"),realId=Requests.text(body,"realPlayerId"),version=Requests.text(body,"mappingVersion");
  if(!gameId.startsWith(PLAYER_PREFIX)||!realId.startsWith("REAL:PL:PLAYER:")||repo.player(gameId)==null)throw new DomainException("INVALID_INPUT","主体ID无效");
  repo.lockMappingRegistry();ensureUnfrozen(version);
  String evidence=body.hasNonNull("evidence")?Requests.text(body,"evidence"):null;
  for(PlayerIdentityMatch old:repo.matches(gameId))if(old.realPlayerId.equals(realId)&&old.mappingVersion.equals(version)&&!"REJECTED".equals(old.status))
   return Json.ok(r,matchMap(old));
  PlayerIdentityMatch m=new PlayerIdentityMatch();m.gamePlayerId=gameId;m.realPlayerId=realId;m.status="CANDIDATE";m.evidence=evidence;m.reviewerId=actor.id;m.mappingVersion=version;m.reviewedAt=Instant.now().toString();repo.save(m);repo.flush();
  return Json.ok(r,matchMap(m));
 }
 private ApiResponse reviewMatch(ApiRequest r,Actor actor,String path){
  String[] parts=path.split("/");long id;
  try{id=Long.parseLong(parts[4]);}catch(NumberFormatException e){throw new DomainException("INVALID_INPUT","匹配ID无效");}
  JsonNode body=Json.body(r);long expected=Requests.version(body);
  repo.lockMappingRegistry();PlayerIdentityMatch match=repo.identity(id);if(match==null)throw new DomainException("NOT_FOUND","候选匹配不存在");
  ensureUnfrozen(match.mappingVersion);
  if(match.version!=expected)throw new DomainException("VERSION_CONFLICT","匹配版本已改变");
  boolean confirm="confirm".equals(parts[5]),revoke="revoke".equals(parts[5]);
  if(revoke?!"CONFIRMED".equals(match.status):!"CANDIDATE".equals(match.status))throw new DomainException("VERSION_CONFLICT","匹配当前状态不允许此审核");
  String evidence=Requests.text(body,confirm?"evidence":"reason");
  if(confirm){
   String publication=r.parameter("catalogPublicationId");
   if(publication==null||publication.isEmpty())throw new DomainException("INVALID_INPUT","catalogPublicationId必填");
   if(!catalog.realPlayerExists(publication,match.realPlayerId))throw new DomainException("NOT_FOUND","现实球员未在指定目录发布中找到");
   repo.lockPlayer(match.gamePlayerId);
   for(PlayerIdentityMatch other:repo.matches(match.gamePlayerId))if(!other.id.equals(match.id)&&match.mappingVersion.equals(other.mappingVersion)&&"CONFIRMED".equals(other.status))
    throw new DomainException("VERSION_CONFLICT","该游戏球员已有确认的现实身份");
   for(PlayerIdentityMatch other:repo.confirmedByReal(match.realPlayerId,match.mappingVersion))if(!other.id.equals(match.id))
    throw new DomainException("VERSION_CONFLICT","该现实球员已有确认的游戏身份");
   match.status="CONFIRMED";
  }else match.status=revoke?"REVOKED":"REJECTED";
  match.evidence=evidence;match.reviewerId=actor.id;match.reviewedAt=Instant.now().toString();repo.flush();
  return Json.ok(r,matchMap(match));
 }
 private Map<String,Object> matchMap(PlayerIdentityMatch m){GamePlayer player=repo.player(m.gamePlayerId);return Json.map("id",m.id,"gamePlayerId",m.gamePlayerId,"gamePlayerName",player==null?null:player.name,"realPlayerId",m.realPlayerId,"status",m.status,"mappingVersion",m.mappingVersion,"evidence",m.evidence,"reviewerId",m.reviewerId,"version",m.version,"reviewedAt",m.reviewedAt);}
}
