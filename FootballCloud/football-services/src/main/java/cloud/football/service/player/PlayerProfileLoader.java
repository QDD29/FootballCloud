package cloud.football.service.player;
import cloud.football.contracts.ApiRequest;
import cloud.football.domain.DomainException;
import cloud.football.ingestion.game.GameFieldDictionary;
import cloud.football.ingestion.game.GamePositionDictionary;
import cloud.football.persistence.catalog.*;
import cloud.football.persistence.game.*;
import cloud.football.service.analytics.*;
import cloud.football.service.game.GameServiceBean;
import cloud.football.service.provenance.PublicationServiceBean;
import cloud.football.service.support.Json;
import java.math.BigDecimal;
import java.util.*;
import javax.ejb.*;

@Stateless @LocalBean
public class PlayerProfileLoader {
 @EJB private CatalogRepository catalog;@EJB private GameRepository games;@EJB private GameServiceBean game;
 @EJB private AnalyticsServiceBean analytics;@EJB private PublicationServiceBean publication;
 public static class Data {
  public Map<String,Object> sources=new LinkedHashMap<>(),availability=new LinkedHashMap<>(),errors=new LinkedHashMap<>();
  public List<Map<String,Object>> realRows=new ArrayList<>(),gameRows=new ArrayList<>();
  public Map<String,String> confirmedGameToReal=new LinkedHashMap<>();
  public Set<String> allowedRealMetrics=new LinkedHashSet<>(),allowedFcCodes=new LinkedHashSet<>();
  public List<Object> metricDefinitions=new ArrayList<>(),attributeDefinitions=new ArrayList<>(),seasons=new ArrayList<>();
 }
 @TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED) public Data load(ApiRequest request){
  Data d=new Data();d.sources.putAll(publication.resolveProfileSources(request));
  for(AnalyticsMetric m:AnalyticsMetric.metrics("REAL")){d.allowedRealMetrics.add(m.code);d.metricDefinitions.add(m.view());}d.allowedFcCodes.addAll(GameFieldDictionary.approved().keySet());for(AnalyticsMetric m:AnalyticsMetric.metrics("GAME"))d.attributeDefinitions.add(m.view());
  readSource(d,request,"REAL",request.parameter("catalogPublicationId")!=null);
  readSource(d,request,"GAME",request.parameter("gameSnapshotId")!=null);return d;
 }
 private void readSource(Data d,ApiRequest request,String source,boolean present){
  if(!present){d.availability.put(source,"UNAVAILABLE");return;}
  try{if("REAL".equals(source))loadReal(d,request);else loadGame(d,request);d.availability.put(source,"AVAILABLE");}
  catch(RuntimeException e){if(e instanceof DomainException&&"INVALID_INPUT".equals(((DomainException)e).code))throw e;
   if("REAL".equals(source))d.realRows.clear();else{d.gameRows.clear();d.confirmedGameToReal.clear();}
   d.availability.put(source,"ERROR");d.errors.put(source,Json.map("code","SOURCE_READ_FAILED","message","该来源读取失败，请重试。"));}
 }
 @SuppressWarnings("unchecked") protected void loadReal(Data d,ApiRequest request){
  String cat=request.parameter("catalogPublicationId"),real=request.parameter("realPublicationId"),season=request.parameter("seasonId");
  if(cat!=null){List<CatalogEntry> seasons=catalog.entries(cat,"SEASON",null,null,0,Integer.MAX_VALUE);seasons.sort(Comparator.comparing((CatalogEntry entry)->entry.startDate,Comparator.nullsLast(Comparator.reverseOrder()))
    .thenComparing(entry->entry.publicId,Comparator.reverseOrder()));
   for(CatalogEntry s:seasons)d.seasons.add(Json.map("id",s.publicId,"name",s.name));
   if(season==null&&!seasons.isEmpty())season=seasons.get(0).publicId;
   if(season!=null&&catalog.entry(cat,season,"SEASON")==null)throw new DomainException("INVALID_INPUT","赛季不属于所选目录");
   d.sources.put("seasonId",season);
   Map<String,Map<String,Object>> facts=new HashMap<>();
   if(real!=null&&season!=null){Map<String,Object> loaded=analytics.realFacts(real,cat,season,new ArrayList<>(d.allowedRealMetrics),false);for(Object object:(List<?>)loaded.get("players")){Map<String,Object> row=(Map<String,Object>)object;facts.put((String)row.get("id"),row);}}
   for(CatalogEntry p:catalog.entries(cat,"PLAYER",null,null,0,Integer.MAX_VALUE)){
    Map<String,Object> stat=facts.get(p.publicId);List<?> teams=stat==null?Collections.emptyList():(List<?>)stat.get("teamIds");
    // A real-season directory is restricted to that season's verified memberships.
    if(season!=null&&stat!=null&&teams.isEmpty())continue;
    Map<String,Object> row=Json.map("id",p.publicId,"name",p.name,"realPlayerId",p.publicId,"position",p.position,"nationality",p.nationality,"realTeamIds",teams,"realTeamNames",stat==null?Collections.emptyList():stat.get("teamNames"),"realMetrics",stat==null?Collections.emptyMap():stat.get("values"),"coverage",stat==null?Collections.emptyMap():stat.get("coverage"));d.realRows.add(row);
   }
  }
 }
 protected void loadGame(Data d,ApiRequest request){
  String snap=request.parameter("gameSnapshotId"),mapping=request.parameter("mappingVersion");
  if(snap!=null){Map<String,Map<String,BigDecimal>> attributes=game.marketAttributes(snap,mapping==null?"UNMATCHED_V1":mapping);Map<String,GamePositionDictionary.Profile> positions=game.marketPositions(snap);
   Map<String,String> teams=new HashMap<>();for(GameTeamSnapshot t:games.teamSnapshots(snap))teams.put(t.gameTeamId,text(t.rawJson,"teamname"));Map<String,String> roster=new HashMap<>();for(GameRosterSnapshot r:games.rosterSnapshots(snap))roster.put(r.gamePlayerId,r.gameTeamId);
   for(GamePlayerSnapshot p:games.playerSnapshots(snap)){String team=roster.get(p.gamePlayerId);GamePositionDictionary.Profile pos=positions.get(p.gamePlayerId);d.gameRows.add(Json.map("id",p.gamePlayerId,"name",text(p.rawJson,"player_name"),"gamePlayerId",p.gamePlayerId,"gameTeamId",team,"gameTeamName",teams.get(team),"positions",pos==null?Collections.emptyList():pos.positions,"position",pos==null?null:pos.display(),"fcAttributes",attributes.getOrDefault(p.gamePlayerId,Collections.emptyMap())));}
   if(mapping!=null)d.confirmedGameToReal.putAll(game.confirmedRealPlayerLinks(mapping));
  }
 }
 public Map<String,Object> detail(Data data,String id){for(Map<String,Object> row:PlayerProfileQuery.merge(data.realRows,data.gameRows,data.confirmedGameToReal))if(id.equals(row.get("id"))||id.equals(row.get("gamePlayerId"))){
  Map<String,Object> real=null,fc=null;for(Map<String,Object> r:data.realRows)if(r.get("id").equals(row.get("realPlayerId")))real=r;for(Map<String,Object> r:data.gameRows)if(r.get("id").equals(row.get("gamePlayerId")))fc=r;
  Object passing=null;
  if(real!=null && analytics!=null && data.sources.get("seasonId")!=null && real.get("realMetrics") instanceof Map
     && ((Map<?,?>)real.get("realMetrics")).get("plPassesOwnHalf")==null)
   passing=analytics.archivedPassing((String)real.get("id"),(String)data.sources.get("seasonId"));
  return Json.map("archivedPassing",passing,"identity",row,"real",real,"game",fc,"sources",data.sources,"availability",data.availability,"errors",data.errors,"metricDefinitions",data.metricDefinitions,"attributeDefinitions",data.attributeDefinitions);
 }throw new DomainException("NOT_FOUND","所选发布中没有此球员");}
 private static String text(String json,String key){try{return Json.MAPPER.readTree(json).path(key).asText(null);}catch(Exception e){throw new DomainException("DATASET_INVALID","球员来源记录无法解析");}}
}
