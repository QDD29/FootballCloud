// 用途：将 FPL 快照物化为可追溯的数据发布。
package cloud.football.service.provenance;
import cloud.football.ingestion.real.*;import cloud.football.persistence.catalog.*;import cloud.football.persistence.real.*;import cloud.football.persistence.provenance.*;
import cloud.football.service.support.Json;import cloud.football.domain.identity.Passwords;
import com.fasterxml.jackson.databind.*;import com.fasterxml.jackson.databind.node.*;
import javax.ejb.*;import java.util.*;

/** Materializes an immutable version. Publication, active release and batch state commit together. */
@Stateless public class FplPublication {
 @EJB private RealRepository real;@EJB private CatalogRepository catalog;@EJB private PublicationRepository publications;
 private static final String PARSER="FPL_API_V1",SOURCE="https://fantasy.premierleague.com/api/",PREFIX="live-";
 static boolean isFplPublication(String id){return id!=null&&id.startsWith(PREFIX);}
 public String publish(SyncRun run,String actor,ActiveRelease active){
  ObjectNode data=SyncPolicy.object(run.payloadJson);FplSnapshot.validate(data);
  String pub=PREFIX+UUID.randomUUID(),hash=Passwords.digest(run.payloadJson),season="REAL:PL:SEASON:"+data.path("season").asText();
  Map<Integer,String> teams=new HashMap<Integer,String>();Map<Integer,JsonNode> matches=new HashMap<Integer,JsonNode>();
  CatalogEntry comp=entry(pub,RealIds.COMPETITION,"COMPETITION","Premier League",null,"PL",hash);comp.region="England";comp.type="LEAGUE";catalog.add(comp);
  catalog.add(entry(pub,season,"SEASON",data.path("season").asText().replace('-','/'),RealIds.COMPETITION,data.path("season").asText(),hash));
  CatalogEntry stage=entry(pub,RealIds.STAGE,"STAGE","League",season,"league",hash);stage.type="LEAGUE";stage.standingsApplicable=true;catalog.add(stage);
  for(JsonNode t:data.path("teams")){String id=RealIds.team(t.path("code").asText());teams.put(t.path("id").asInt(),id);catalog.add(entry(pub,id,"TEAM",t.path("name").asText(),season,t.path("code").asText(),hash));}
  for(JsonNode p:data.path("players")){
   String id=RealIds.player(p.path("code").asText()),name=(p.path("first_name").asText()+" "+p.path("second_name").asText()).trim();if(name.isEmpty())name=p.path("web_name").asText();
   CatalogEntry e=entry(pub,id,"PLAYER",name,null,p.path("code").asText(),hash);e.aliases=p.path("web_name").asText();int type=p.path("element_type").asInt();e.position=type==1?"GKP":type==2?"DEF":type==3?"MID":type==4?"FWD":null;catalog.add(e);
   CatalogMembership m=new CatalogMembership();m.id=pub+"|MEMBER:"+id;m.publicationId=pub;m.playerId=id;m.teamId=teams.get(p.path("team").asInt());m.seasonId=season;m.associationType="SEASON_ROSTER";m.observedAt=java.time.Instant.ofEpochMilli(run.finishedAt).toString();m.packageHash=hash;m.sourcePath=SOURCE+"bootstrap-static/";m.parserVersion=PARSER;m.evidenceRef=run.id;catalog.add(m);
   CatalogSource source=new CatalogSource();source.id=pub+"|"+id;source.publicationId=pub;source.sourceId=id;source.rawJson=p.toString();source.packageHash=hash;source.sourcePath=m.sourcePath;source.parserVersion=PARSER;catalog.add(source);
  }
  for(JsonNode f:data.path("matches")){
   matches.put(f.path("id").asInt(),f);RealMatch m=new RealMatch();m.publicationId=pub;m.publicId=RealIds.match(f.path("code").asText());m.id=pub+"|"+m.publicId;m.externalCode=f.path("code").asText();m.seasonId=season;m.stageId=RealIds.STAGE;m.homeTeamId=teams.get(f.path("team_h").asInt());m.awayTeamId=teams.get(f.path("team_a").asInt());m.kickoffUtc=text(f,"kickoff_time");m.gameweek=number(f,"event");m.finished=f.path("finished").asBoolean();m.homeGoals=number(f,"team_h_score");m.awayGoals=number(f,"team_a_score");m.rawJson=f.toString();m.packageHash=hash;m.sourcePath=SOURCE+"fixtures/";m.parserVersion=PARSER;m.definitionVersion="FPL_R2";real.add(m);
  }
  int count=0;Set<String> appearances=new HashSet<String>();for(JsonNode p:data.path("players"))for(JsonNode row:data.path("histories").path(p.path("id").asText())){
   JsonNode f=matches.get(row.path("fixture").asInt());RealPlayerMatch s=new RealPlayerMatch();s.publicationId=pub;s.playerId=RealIds.player(p.path("code").asText());s.matchId=RealIds.match(f.path("code").asText());s.id=pub+"|"+s.playerId+"|"+s.matchId;s.fplElement=p.path("id").asText();s.sourceGroupingTeamId=teams.get(p.path("team").asInt());s.matchTeamId=teams.get(f.path(row.path("was_home").asBoolean()?"team_h":"team_a").asInt());s.attributionQuality="CONFIRMED_PARTICIPANT";
   s.minutes=number(row,"minutes");s.starts=number(row,"starts");s.goals=number(row,"goals_scored");s.fplAssists=number(row,"assists");s.ownGoals=number(row,"own_goals");s.yellowCards=number(row,"yellow_cards");s.redCards=number(row,"red_cards");s.saves=number(row,"saves");s.fplCleanSheets=number(row,"clean_sheets");s.rawJson=row.toString();s.packageHash=hash;s.sourcePath=SOURCE+"element-summary/"+s.fplElement+"/";s.parserVersion=PARSER;s.definitionVersion="FPL_R2";real.add(s);count++;
   if(s.minutes!=null&&s.minutes>0&&appearances.add(s.playerId+"|"+s.matchTeamId)){CatalogMembership m=new CatalogMembership();m.id=pub+"|APPEARANCE:"+s.playerId+":"+s.matchTeamId;m.publicationId=pub;m.playerId=s.playerId;m.teamId=s.matchTeamId;m.seasonId=season;m.associationType="MATCH_APPEARANCE";m.packageHash=hash;m.sourcePath=s.sourcePath;m.parserVersion=PARSER;m.evidenceRef=s.matchId;catalog.add(m);}
  }
  // FPL totals stay in the raw player record; they are never written into PL_R4 fields.
  SourceArtifact artifact=new SourceArtifact();artifact.id="source-"+UUID.randomUUID();artifact.type="REAL";artifact.packageHash=hash;artifact.localPath="sync-db:"+run.id;artifact.name="FPL official snapshot";artifact.size=run.payloadJson.length();artifact.createdAt=System.currentTimeMillis();publications.save(artifact);
  ImportBatch b=new ImportBatch();b.id="batch-"+UUID.randomUUID();b.importKey=Passwords.digest(pub);b.artifactId=artifact.id;b.type="REAL";b.status="PUBLISHED";b.dataVersion=pub;b.parserVersion=PARSER;b.ruleVersion="FPL_RULE_V1";b.createdAt=run.startedAt;b.finishedAt=System.currentTimeMillis();b.countsJson=Json.stringify(Json.map("matches",matches.size(),"players",data.path("players").size(),"playerMatches",count));publications.save(b);
  ReleaseManifest previous=active.releaseId==null?null:publications.release(active.releaseId);ReleaseManifest release=new ReleaseManifest();release.id="release-"+UUID.randomUUID();release.realPublicationId=pub;release.catalogPublicationId=pub;release.gameSnapshotId=previous==null?null:previous.gameSnapshotId;release.identityMappingVersion=previous==null?"UNMATCHED_V1":previous.identityMappingVersion;release.createdBy=actor;release.createdAt=System.currentTimeMillis();publications.save(release);active.releaseId=release.id;return release.id;
 }
 private static Integer number(JsonNode row,String key){return row.hasNonNull(key)?row.get(key).intValue():null;}
 private static String text(JsonNode row,String key){return row.hasNonNull(key)?row.get(key).asText():null;}
 private static CatalogEntry entry(String pub,String id,String kind,String name,String parent,String source,String hash){CatalogEntry e=new CatalogEntry();e.id=pub+"|"+id;e.publicationId=pub;e.publicId=id;e.kind=kind;e.name=name;e.parentId=parent;e.sourceId=source;e.coverage="PARTIAL";e.packageHash=hash;e.sourcePath=SOURCE+"bootstrap-static/";e.parserVersion=PARSER;return e;}
}
