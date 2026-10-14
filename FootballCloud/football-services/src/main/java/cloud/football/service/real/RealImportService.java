package cloud.football.service.real;

import cloud.football.domain.DomainException;
import cloud.football.ingestion.common.CsvTable;
import cloud.football.ingestion.real.RealIds;
import cloud.football.ingestion.real.RealPlCsvAdapter;
import cloud.football.persistence.catalog.CatalogEntry;
import cloud.football.persistence.catalog.CatalogMembership;
import cloud.football.persistence.catalog.CatalogRepository;
import cloud.football.persistence.real.RealMatch;
import cloud.football.persistence.real.RealPlayerMatch;
import cloud.football.persistence.real.RealPlayerSeason;
import cloud.football.persistence.real.RealRepository;
import cloud.football.persistence.real.RealTeamMatch;
import cloud.football.service.support.Json;
import java.io.IOException;
import java.nio.file.Path;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.ejb.EJB;
import javax.ejb.Stateless;

@Stateless
public class RealImportService {
    @EJB private RealRepository real;
    @EJB private CatalogRepository catalog;
    private static final class Observation {
        final Map<String,String> fields; final String path; final long row;
        Observation(CsvTable.Row r,String path){this.fields=r.values;this.path=path;this.row=r.number;}
        String get(String key){return fields.get(key);}
        String required(String key){String value=get(key);if(value==null||value.isEmpty())throw invalid("Missing "+key+" at "+path+":"+row);return value;}
    }
    private static final class Player {
        String code,name,position,team,path;long row;
        Player(String code,String name,String position,String team,String path,long row){this.code=code;this.name=name;this.position=position;this.team=team;this.path=path;this.row=row;}
    }
    public Map<String,Integer> importDirectory(Path root,String publicationId,String packageHash) {
        return importDirectory(root,publicationId,publicationId,packageHash);
    }
    /** One transaction; only an external publication switch makes the immutable rows visible. */
    public Map<String,Integer> importDirectory(Path root,String realPublicationId,String catalogPublicationId,String packageHash) {
        if(blank(realPublicationId)||blank(catalogPublicationId)||packageHash==null||!packageHash.matches("[0-9a-fA-F]{64}"))
            throw invalid("publication IDs and SHA-256 package hash required");
        if(real.count(realPublicationId)!=0||catalog.count(catalogPublicationId)!=0)
            throw new DomainException("VERSION_CONFLICT","Publication ID already imported");
        try {
            RealPlCsvAdapter.PackageFiles files=new RealPlCsvAdapter().inspectSource(root);
            List<Observation> fixtureRows=load(files.fixtures);
            Map<String,Observation> fixtureByCode=new LinkedHashMap<String,Observation>();
            for(Observation row:fixtureRows)if(fixtureByCode.put(row.required("code"),row)!=null)throw invalid("Duplicate fixture code");

            Map<String,String> fplToPl=new HashMap<String,String>();
            Map<String,String> plToFpl=new HashMap<String,String>();
            Map<String,Set<String>> participants=new HashMap<String,Set<String>>();
            Map<String,Observation> teamRows=new LinkedHashMap<String,Observation>();
            List<Observation> teamStats=new ArrayList<Observation>();
            for(RealPlCsvAdapter.Source source:files.teamMatches)for(Observation row:load(source)) {
                String code=row.required("matchId"),plTeam=row.required("team_id"),venue=row.required("venue");
                Observation fixture=fixtureByCode.get(code);
                if(fixture==null)throw invalid("R3 orphan matchId "+code);
                String fplTeam="Home".equalsIgnoreCase(venue)?fixture.required("team_h"):
                    "Away".equalsIgnoreCase(venue)?fixture.required("team_a"):null;
                if(fplTeam==null)throw invalid("R3 unknown venue "+venue);
                String prior=fplToPl.putIfAbsent(fplTeam,plTeam);
                if(prior!=null&&!prior.equals(plTeam))throw invalid("Inconsistent R1/R3 team mapping");
                prior=plToFpl.putIfAbsent(plTeam,fplTeam);
                if(prior!=null&&!prior.equals(fplTeam))throw invalid("R1/R3 team mapping not one-to-one");
                if(!participants.computeIfAbsent(code,k->new HashSet<String>()).add(plTeam))throw invalid("Duplicate team-match "+code+"/"+plTeam);
                teamRows.putIfAbsent(plTeam,row);
                teamStats.add(row);
            }
            for(Observation fixture:fixtureRows) {
                String code=fixture.required("code");
                if(!participants.containsKey(code)||participants.get(code).size()!=2)throw invalid("Fixture must have two team rows: "+code);
                if(fplToPl.get(fixture.required("team_h")).equals(fplToPl.get(fixture.required("team_a"))))throw invalid("Identical home/away");
            }
            int written=0;
            for(Observation row:fixtureRows) {
                String code=row.required("code");RealMatch m=new RealMatch();
                m.id=RealIds.row(realPublicationId,RealIds.match(code));m.publicId=RealIds.match(code);m.publicationId=realPublicationId;
                m.externalCode=code;m.seasonId=RealIds.SEASON;m.stageId=RealIds.STAGE;
                m.homeTeamId=RealIds.team(fplToPl.get(row.required("team_h")));
                m.awayTeamId=RealIds.team(fplToPl.get(row.required("team_a")));
                m.kickoffUtc=row.get("kickoff_time");m.gameweek=number(row.get("event"));
                m.finished="True".equalsIgnoreCase(row.get("finished"));
                m.homeGoals=number(row.get("team_h_score"));m.awayGoals=number(row.get("team_a_score"));
                if(m.finished&&(m.homeGoals==null||m.awayGoals==null))throw invalid("Finished match missing score");
                m.rawJson=Json.stringify(row.fields);m.packageHash=packageHash;m.sourcePath=row.path;m.logicalRow=row.row;
                m.parserVersion=RealPlCsvAdapter.PARSER_VERSION;m.definitionVersion=RealPlCsvAdapter.DEFINITION_VERSION;
                real.add(m);if(++written%500==0)real.flushClear();
            }
            written=0;
            for(Observation row:teamStats) {
                RealTeamMatch s=new RealTeamMatch();s.publicationId=realPublicationId;
                s.matchId=RealIds.match(row.required("matchId"));s.teamId=RealIds.team(row.required("team_id"));
                s.id=RealIds.row(realPublicationId,s.matchId+":"+s.teamId);s.venue=row.required("venue");
                s.rawJson=Json.stringify(row.fields);s.packageHash=packageHash;s.sourcePath=row.path;s.logicalRow=row.row;
                s.parserVersion=RealPlCsvAdapter.PARSER_VERSION;s.definitionVersion=RealPlCsvAdapter.DEFINITION_VERSION;
                real.add(s);if(++written%500==0)real.flushClear();
            }
            Map<String,Player> players=new LinkedHashMap<String,Player>();
            Map<String,Map<String,Player>> r2Evidence=new HashMap<String,Map<String,Player>>();
            Map<String,Map<String,Player>> appearanceEvidence=new HashMap<String,Map<String,Player>>();
            Set<String> playerMatchKeys=new HashSet<String>();
            final int[] r2Count={0},anomalies={0};
            files.playerGameweeks.read(r->{
                Observation row=new Observation(r,files.playerGameweeks.relativePath);
                String code=row.required("fixture_code"),playerCode=row.required("player_code"),team=row.required("team_code");
                if(!fixtureByCode.containsKey(code))throw invalid("R2 orphan fixture "+code);
                if(!teamRows.containsKey(team))throw invalid("R2 unknown team "+team);
                if(!playerMatchKeys.add(playerCode+"/"+code))throw invalid("Duplicate player-match " + playerCode+"/"+code);
                String name=(row.required("first_name")+" "+row.required("second_name")).trim();
                players.putIfAbsent(playerCode,new Player(playerCode,name,row.get("position"),team,row.path,row.row));
                r2Evidence.computeIfAbsent(playerCode,k->new LinkedHashMap<String,Player>())
                    .putIfAbsent(team,new Player(playerCode,name,row.get("position"),team,row.path,row.row));
                RealPlayerMatch s=new RealPlayerMatch();s.publicationId=realPublicationId;
                s.matchId=RealIds.match(code);s.playerId=RealIds.player(playerCode);
                s.id=RealIds.row(realPublicationId,s.playerId+":"+s.matchId);
                s.sourceGroupingTeamId=RealIds.team(team);
                if(participants.get(code).contains(team)){s.matchTeamId=RealIds.team(team);s.attributionQuality="CONFIRMED_PARTICIPANT";}
                else{s.matchTeamId=null;s.attributionQuality="PENDING_REVIEW";}
                s.fplElement=row.get("element");s.minutes=number(row.get("minutes"));s.starts=number(row.get("starts"));
                s.goals=number(row.get("goals_scored"));s.fplAssists=number(row.get("assists"));s.ownGoals=number(row.get("own_goals"));
                s.yellowCards=number(row.get("yellow_cards"));s.redCards=number(row.get("red_cards"));
                s.saves=number(row.get("saves"));s.fplCleanSheets=number(row.get("clean_sheets"));
                s.rawJson=Json.stringify(row.fields);s.packageHash=packageHash;s.sourcePath=row.path;s.logicalRow=row.row;
                s.parserVersion=RealPlCsvAdapter.PARSER_VERSION;s.definitionVersion=RealPlCsvAdapter.DEFINITION_VERSION;
                HistoricalAttribution.apply(s,participants.get(code));
                if("PENDING_REVIEW".equals(s.attributionQuality))anomalies[0]++;
                if(s.matchTeamId!=null&&s.minutes!=null&&s.minutes>0) {
                    String appearedTeam=s.matchTeamId.substring(s.matchTeamId.lastIndexOf(':')+1);
                    appearanceEvidence.computeIfAbsent(playerCode,k->new LinkedHashMap<String,Player>())
                        .putIfAbsent(appearedTeam,new Player(playerCode,name,row.get("position"),appearedTeam,row.path,row.row));
                }
                real.add(s);if(++r2Count[0]%500==0)real.flushClear();
            });
            Set<String> r4Seen=new HashSet<String>();
            Map<String,Player> r4Evidence=new HashMap<String,Player>();
            final int[] r4Count={0};
            for(RealPlCsvAdapter.Source source:files.playerSeasons)source.read(r->{
                Observation row=new Observation(r,source.relativePath);
                String playerCode=row.required("playerId"),team=row.required("team_id");
                if(!"2025-26".equals(row.required("season")))throw invalid("R4 season does not match package");
                if(!teamRows.containsKey(team))throw invalid("R4 unknown team "+team);
                if(!r4Seen.add(playerCode))throw invalid("Duplicate R4 playerId "+playerCode);
                r4Evidence.put(playerCode,new Player(playerCode,row.required("playerName"),row.get("position"),team,row.path,row.row));
                players.putIfAbsent(playerCode,new Player(playerCode,row.required("playerName"),row.get("position"),team,row.path,row.row));
                RealPlayerSeason s=new RealPlayerSeason();s.publicationId=realPublicationId;
                s.playerId=RealIds.player(playerCode);s.id=RealIds.row(realPublicationId,s.playerId+":PL_SEASON");
                s.sourceGroupingTeamId=RealIds.team(team);s.seasonId=RealIds.SEASON;
                s.plGoals=number(row.get("goals"));s.plGoalAssists=number(row.get("goalAssists"));
                s.appearances=number(row.get("appearances"));s.timePlayed=number(row.get("timePlayed"));
                s.rawJson=Json.stringify(row.fields);s.packageHash=packageHash;s.sourcePath=row.path;s.logicalRow=row.row;
                s.parserVersion=RealPlCsvAdapter.PARSER_VERSION;s.definitionVersion=RealPlCsvAdapter.DEFINITION_VERSION;
                real.add(s);if(++r4Count[0]%500==0)real.flushClear();
            });
            addCatalog(files,teamRows,players,r2Evidence,r4Evidence,appearanceEvidence,catalogPublicationId,packageHash);
            Map<String,Integer> counts=new LinkedHashMap<String,Integer>();
            counts.put("matches",fixtureRows.size());counts.put("teamMatchStats",teamStats.size());
            counts.put("playerMatchStats",r2Count[0]);counts.put("playerSeasonStats",r4Count[0]);
            counts.put("players",players.size());counts.put("teams",teamRows.size());counts.put("pendingAttribution",anomalies[0]);
            return counts;
        } catch(IOException e) { throw new DomainException("DATASET_INVALID",e.getMessage()); }
    }
    private void addCatalog(RealPlCsvAdapter.PackageFiles files,Map<String,Observation> teams,
            Map<String,Player> players,Map<String,Map<String,Player>> r2Evidence,Map<String,Player> r4Evidence,Map<String,Map<String,Player>> appearanceEvidence,
            String publication,String hash) {
        CatalogEntry competition=entry(publication,RealIds.COMPETITION,"COMPETITION","Premier League",null,"PL",hash,
            files.fixtures.relativePath,1);competition.region="England";competition.type="LEAGUE";competition.coverage="AVAILABLE";catalog.add(competition);
        CatalogEntry season=entry(publication,RealIds.SEASON,"SEASON","2025/26",RealIds.COMPETITION,"2025-26",hash,
            files.fixtures.relativePath,1);season.coverage="AVAILABLE";catalog.add(season);
        CatalogEntry stage=entry(publication,RealIds.STAGE,"STAGE","League",RealIds.SEASON,"league",hash,
            files.fixtures.relativePath,1);stage.type="LEAGUE";stage.standingsApplicable=true;stage.coverage="AVAILABLE";catalog.add(stage);
        int n=0;
        for(Map.Entry<String,Observation> item:teams.entrySet()) {
            Observation source=item.getValue();
            CatalogEntry team=entry(publication,RealIds.team(item.getKey()),"TEAM",source.required("team"),RealIds.SEASON,item.getKey(),hash,source.path,source.row);
            team.coverage="AVAILABLE";catalog.add(team);if(++n%500==0)catalog.flushClear();
        }
        for(Player p:players.values()) {
            CatalogEntry player=entry(publication,RealIds.player(p.code),"PLAYER",p.name,null,p.code,hash,p.path,p.row);
            player.position=p.position;player.coverage="PARTIAL";catalog.add(player);
            Map<String,Player> grouped=r2Evidence.get(p.code);
            if(grouped!=null)for(Player evidence:grouped.values())
                addMembership(publication,player.publicId,evidence,"SOURCE_GROUPING",hash);
            Player seasonEvidence=r4Evidence.get(p.code);
            if(seasonEvidence!=null)addMembership(publication,player.publicId,seasonEvidence,"SEASON_ASSOCIATION",hash);
            Map<String,Player> appearances=appearanceEvidence.get(p.code);
            if(appearances!=null)for(Player evidence:appearances.values())
                addMembership(publication,player.publicId,evidence,"MATCH_APPEARANCE",hash);
            if(++n%500==0)catalog.flushClear();
        }
    }
    private void addMembership(String publication,String playerId,Player evidence,String type,String hash) {
        CatalogMembership m=new CatalogMembership();m.publicationId=publication;m.playerId=playerId;
        m.teamId=RealIds.team(evidence.team);m.seasonId=RealIds.SEASON;m.associationType=type;
        m.id=RealIds.row(publication,"MEMBER:"+type+":"+playerId+":"+evidence.team);
        m.packageHash=hash;m.sourcePath=evidence.path;m.logicalRow=evidence.row;m.parserVersion=RealPlCsvAdapter.PARSER_VERSION;
        m.evidenceRef=m.sourcePath+"#row="+m.logicalRow;catalog.add(m);
    }
    private static CatalogEntry entry(String pub,String publicId,String kind,String name,String parent,String sourceId,String hash,String path,long row) {
        CatalogEntry e=new CatalogEntry();e.id=RealIds.row(pub,publicId);e.publicationId=pub;e.publicId=publicId;e.kind=kind;
        e.name=name;e.parentId=parent;e.sourceId=sourceId;e.packageHash=hash;e.sourcePath=path;e.logicalRow=row;
        e.parserVersion=RealPlCsvAdapter.PARSER_VERSION;return e;
    }
    private static List<Observation> load(RealPlCsvAdapter.Source source) throws IOException {
        List<Observation> rows=new ArrayList<Observation>();source.read(r->rows.add(new Observation(r,source.relativePath)));return rows;
    }
    private static Integer number(String raw) {
        if(raw==null||raw.trim().isEmpty())return null;
        try{return new BigDecimal(raw).intValueExact();}
        catch(NumberFormatException|ArithmeticException e){throw invalid("Invalid integral metric: "+raw);}
    }
    private static boolean blank(String value){return value==null||value.trim().isEmpty();}
    private static DomainException invalid(String message){return new DomainException("DATASET_INVALID",message);}
}
