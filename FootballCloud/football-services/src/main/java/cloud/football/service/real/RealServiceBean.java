// 用途：提供英超赛程、榜单和逐场统计。
package cloud.football.service.real;

import cloud.football.contracts.Actor;
import cloud.football.contracts.ApiRequest;
import cloud.football.contracts.ApiResponse;
import cloud.football.domain.DomainException;
import cloud.football.domain.real.StandingsCalculator;
import cloud.football.persistence.real.RealMatch;
import cloud.football.persistence.real.RealPlayerMatch;
import cloud.football.persistence.real.RealPlayerSeason;
import cloud.football.persistence.real.RealRepository;
import cloud.football.persistence.real.RealTeamMatch;
import cloud.football.service.support.DomainEndpoint;
import cloud.football.service.support.Json;
import cloud.football.service.support.Requests;
import cloud.football.service.catalog.CatalogSearch;
import cloud.football.persistence.catalog.CatalogEntry;
import cloud.football.persistence.catalog.CatalogRepository;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.nio.file.Path;
import javax.ejb.EJB;
import javax.ejb.LocalBean;
import javax.ejb.Stateless;

@Stateless @LocalBean
public class RealServiceBean implements DomainEndpoint {
    @EJB private RealRepository real;
    @EJB private MatchTimeline timeline;
    @EJB private RealImportService importer;
    @EJB private CatalogRepository catalog;
    public Map<String,Integer> importDirectory(Path root,String publicationId,String packageHash) {
        return importer.importDirectory(root,publicationId,packageHash);
    }
    public Map<String,Integer> importDirectory(Path root,String realPublicationId,String catalogPublicationId,String packageHash) {
        return importer.importDirectory(root,realPublicationId,catalogPublicationId,packageHash);
    }
    public ApiResponse handle(ApiRequest request, Actor actor) {
        Requests.method(request,"GET");
        String pub=required(request,"realPublicationId");
        String path=request.path;
        if(path.matches("/matches/REAL:PL:MATCH:[0-9]{1,10}/timeline")) {
            String id = path.substring(9, path.lastIndexOf('/'));
            RealMatch fixture = real.match(pub,id);
            if(fixture==null)throw new DomainException("NOT_FOUND","比赛不存在");
            List<Map<String,Object>> events = timeline.load(id.substring(id.lastIndexOf(':')+1),fixture.finished);
            if(events==null)return Json.error(request,503,"TIMELINE_UNAVAILABLE","比赛时间线加载失败，请重试");
            return Json.ok(request,Json.map("matchId",id,"source","Premier League","events",events));
        }
        if("/matches".equals(path))return matches(request,pub);
        if(path.startsWith("/matches/") && path.indexOf('/',9)<0)return match(request,pub,path.substring(9));
        if("/standings".equals(path))return standings(request,pub);
        if("/leaderboards".equals(path))return leaderboard(request,pub);
        if(path.startsWith("/players/") && path.endsWith("/statistics"))
            return playerStatistics(request,pub,path.substring(9,path.length()-11));
        throw new DomainException("NOT_FOUND","现实统计接口不存在");
    }
    private ApiResponse matches(ApiRequest r,String pub) {
        int page=Requests.page(r),size=Requests.size(r);
        MatchFilter filter = new MatchFilter(r);
        List<Map<String,Object>> list=new ArrayList<Map<String,Object>>();
        String query=CatalogSearch.query(r);
        if(query==null) {
            for(RealMatch m:fixtures(pub,filter,(page-1)*size,size))list.add(RealMatchView.fixture(m));
            return Json.ok(r,list,Json.map("page",page,"pageSize",size,"total",
                real.countMatches(pub,filter.season,filter.stage,filter.team,filter.date,filter.gameweek)),Collections.emptyList());
        }
        String catalogPub=required(r,"catalogPublicationId");
        List<String> playerIds=new ArrayList<>(CatalogSearch.matchingPlayerIds(catalog,catalogPub,query));
        java.util.Set<String> played=new java.util.HashSet<>(real.appearedMatches(pub,playerIds));
        java.util.Set<String> teamIds=new java.util.HashSet<>();
        for(CatalogEntry entry:catalog.entries(catalogPub,"TEAM",filter.season,null,0,Integer.MAX_VALUE))if(CatalogSearch.nameMatches(entry,query))teamIds.add(entry.publicId);
        List<RealMatch> selected=new ArrayList<>();
        for(RealMatch match:fixtures(pub,filter,0,Integer.MAX_VALUE))
            if(played.contains(match.publicId)||teamIds.contains(match.homeTeamId)||teamIds.contains(match.awayTeamId)
                ||match.kickoffUtc!=null&&match.kickoffUtc.startsWith(query))selected.add(match);
        int from=Math.min(selected.size(),(page-1)*size),to=Math.min(selected.size(),from+size);
        for(RealMatch match:selected.subList(from,to))list.add(RealMatchView.fixture(match));
        return Json.ok(r,list,Json.map("page",page,"pageSize",size,"total",selected.size()),Collections.emptyList());
    }
    private ApiResponse match(ApiRequest r,String pub,String id) {
        RealMatch m=real.match(pub,id);
        if(m==null)throw new DomainException("NOT_FOUND","比赛不存在");
        Map<String,Object> out=RealMatchView.fixture(m);
        List<Map<String,Object>> teams=new ArrayList<Map<String,Object>>();
        for(RealTeamMatch s:real.teamStats(pub,id))teams.add(RealMatchView.team(s));
        List<Map<String,Object>> players=new ArrayList<Map<String,Object>>();
        for(RealPlayerMatch s:real.matchPlayers(pub,id))players.add(RealMatchView.player(s));
        out.put("teamStatistics",teams);out.put("playerStatistics",players);
        return Json.ok(r,out);
    }
    private ApiResponse standings(ApiRequest r,String pub) {
        String season=required(r,"seasonId"),stage=r.parameter("stageId");
        if(stage==null)stage="REAL:PL:STAGE:LEAGUE";
        if(!"REAL:PL:STAGE:LEAGUE".equals(stage))
            return Json.ok(r,Json.map("availability","NOT_APPLICABLE","entries",Collections.emptyList()));
        List<StandingsCalculator.MatchResult> fixtures=new ArrayList<StandingsCalculator.MatchResult>();
        for(RealMatch m:real.allMatches(pub,season,stage))fixtures.add(new StandingsCalculator.MatchResult(m.publicId,m.homeTeamId,m.awayTeamId,m.homeGoals,m.awayGoals,m.finished));
        List<StandingsCalculator.Entry> entries=new StandingsCalculator().calculate(fixtures);
        String query=CatalogSearch.query(r);
        if(query!=null) {
            String catalogPub=required(r,"catalogPublicationId");java.util.Set<String> teamIds=new java.util.HashSet<>();
            java.util.Set<String> players=CatalogSearch.matchingPlayerIds(catalog,catalogPub,query);
            for(CatalogEntry team:catalog.entries(catalogPub,"TEAM",season,null,0,Integer.MAX_VALUE))if(CatalogSearch.nameMatches(team,query))teamIds.add(team.publicId);
            for(cloud.football.persistence.catalog.CatalogMembership member:catalog.allMemberships(catalogPub))
                if(players.contains(member.playerId)&&CatalogSearch.actualMembership(member)&&season.equals(member.seasonId))teamIds.add(member.teamId);
            List<StandingsCalculator.Entry> selected=new ArrayList<>();for(StandingsCalculator.Entry entry:entries)if(teamIds.contains(entry.teamId))selected.add(entry);entries=selected;
        }
        return Json.ok(r,Json.map("availability",fixtures.isEmpty()?"NOT_PROVIDED":"AVAILABLE",
            "ruleVersion","pl-3-1-0-goal-difference-goals-v1","entries",entries,
            "source","R1 fixture results"));
    }
    private ApiResponse leaderboard(ApiRequest r,String pub) {
        String metric=required(r,"metricDefinitionId"),season=required(r,"seasonId"),team=r.parameter("teamId");
        if(catalog.entry(required(r,"catalogPublicationId"),season,"SEASON")==null)return Json.ok(r,Json.map("availability","NOT_PROVIDED","entries",Collections.emptyList()));
        String field=metricField(metric);
        if(field==null)throw new DomainException("UNSUPPORTED_METRIC","指标未支持");
        if("plGoalAssists".equals(field) && team!=null)throw new DomainException("UNSUPPORTED_METRIC","PL赛季助攻不能可靠分队");
        Map<String,Long> totals=new HashMap<String,Long>();
        Map<String,Integer> coverage=new HashMap<String,Integer>();
        if("plGoalAssists".equals(field)) {
            for(RealPlayerSeason s:real.allPlayerSeasons(pub,season))if(s.plGoalAssists!=null) {
                totals.put(s.playerId,totals.getOrDefault(s.playerId,0L)+s.plGoalAssists);
                coverage.put(s.playerId,coverage.getOrDefault(s.playerId,0)+1);
            }
        } else {
            for(RealPlayerMatch s:real.allPlayerMatches(pub)) {
                if(team!=null&&!team.equals(s.matchTeamId))continue;
                Integer v=fieldValue(s,field);
                if(v==null)continue;
                totals.put(s.playerId,totals.getOrDefault(s.playerId,0L)+v);
                coverage.put(s.playerId,coverage.getOrDefault(s.playerId,0)+1);
            }
        }
        List<Map.Entry<String,Long>> sorted=new ArrayList<Map.Entry<String,Long>>(totals.entrySet());
        sorted.sort((a,b)->{int c=Long.compare(b.getValue(),a.getValue());return c!=0?c:a.getKey().compareTo(b.getKey());});
        int page=Requests.page(r),size=Requests.size(r);
        String query=CatalogSearch.query(r);java.util.Set<String> matched=query==null?null:CatalogSearch.matchingPlayerOrTeamIds(catalog,required(r,"catalogPublicationId"),query,season);
        List<Integer> selected=new ArrayList<>();
        for(int i=0;i<sorted.size();i++)if(matched==null||matched.contains(sorted.get(i).getKey()))selected.add(i);
        int from=Math.min(selected.size(),(page-1)*size),to=Math.min(selected.size(),from+size);
        List<Map<String,Object>> entries=new ArrayList<Map<String,Object>>();
        for(int i=from;i<to;i++) {
            int index=selected.get(i);Map.Entry<String,Long> e=sorted.get(index);
            entries.add(Json.map("rank",index+1,"ordinal",index+1,"targetPage",index/size+1,"playerId",e.getKey(),"value",e.getValue(),"observedRows",coverage.get(e.getKey())));
        }
        List<String> warnings=new ArrayList<String>();
        if(team!=null)warnings.add("已排除比赛球队归属待核对的球员记录");
        return Json.ok(r,Json.map("metricDefinitionId",metric,"sourceDefinition","plGoalAssists".equals(field)?"PL_R4":"FPL_R2",
            "availability",entries.isEmpty()?"NOT_PROVIDED":"AVAILABLE","entries",entries,"totalRanked",sorted.size(),
            "matchedPlayerIds",matched==null?Collections.emptyList():matched),
            Json.map("page",page,"pageSize",size,"total",selected.size()),warnings);
    }
    private ApiResponse playerStatistics(ApiRequest r,String pub,String id) {
        String requestedSeason=r.parameter("seasonId");
        if(requestedSeason!=null&&catalog.entry(required(r,"catalogPublicationId"),requestedSeason,"SEASON")==null)
            return Json.ok(r,Json.map("availability","NOT_PROVIDED","playerId",id,"playerMatches",Collections.emptyList(),"plSeasonObservations",Collections.emptyList()));
        List<Map<String,Object>> matches=new ArrayList<Map<String,Object>>();
        List<RealPlayerMatch> playerRows=real.playerMatches(pub,id);
        Map<String,RealMatch> fixtures=PlayerStatisticsView.fixtures(playerRows.isEmpty()?Collections.emptyList():real.matches(pub,requestedSeason,null,null,null,null,0,Integer.MAX_VALUE));
        for(RealPlayerMatch s:playerRows) {
            if(requestedSeason!=null&&(fixtures.get(s.matchId)==null||!requestedSeason.equals(fixtures.get(s.matchId).seasonId)))continue;
            Map<String,Object> row=RealMatchView.player(s);
            PlayerStatisticsView.attachFixture(row,s,fixtures.get(s.matchId));
            matches.add(row);
        }
        List<Map<String,Object>> seasons=new ArrayList<Map<String,Object>>();
        for(RealPlayerSeason s:real.playerSeasons(pub,id))seasons.add(Json.map("seasonId",s.seasonId,"sourceGroupingTeamId",s.sourceGroupingTeamId,
            "plGoals",s.plGoals,"plGoalAssists",s.plGoalAssists,"appearances",s.appearances,"timePlayed",s.timePlayed,
            "rawFields",RealMatchView.rawFields(s.rawJson),"sourcePath",s.sourcePath,"logicalRow",s.logicalRow));
        if(matches.isEmpty()&&seasons.isEmpty()&&catalog.entry(required(r,"catalogPublicationId"),id,"PLAYER")==null)throw new DomainException("NOT_FOUND","球员统计不存在");
        return Json.ok(r,Json.map("playerId",id,"fplDerived",PlayerStatisticsView.totals(playerRows),
            "playerMatches",matches,"plSeasonObservations",seasons));
    }
    private static String metricField(String metric) {
        switch(metric) {
            case "FPL_GOALS":return "goals";case "FPL_ASSISTS":return "fplAssists";
            case "FPL_MINUTES":return "minutes";case "FPL_STARTS":return "starts";
            case "FPL_YELLOW_CARDS":return "yellowCards";case "FPL_RED_CARDS":return "redCards";
            case "FPL_SAVES":return "saves";case "FPL_CLEAN_SHEETS":return "fplCleanSheets";
            case "PL_GOAL_ASSISTS":return "plGoalAssists";default:return null;
        }
    }
    private static Integer fieldValue(RealPlayerMatch s,String field) {
        switch(field) {
            case "goals":return s.goals;case "fplAssists":return s.fplAssists;case "minutes":return s.minutes;
            case "starts":return s.starts;case "yellowCards":return s.yellowCards;case "redCards":return s.redCards;
            case "saves":return s.saves;case "fplCleanSheets":return s.fplCleanSheets;default:return null;
        }
    }
    private List<RealMatch> fixtures(String publication, MatchFilter filter, int offset, int limit) {
        return real.matches(publication, filter.season, filter.stage, filter.team, filter.date, filter.gameweek,
            offset, limit);
    }

    private static final class MatchFilter {
        final String season, stage, team, date, gameweek;

        MatchFilter(ApiRequest request) {
            season = request.parameter("seasonId");
            stage = request.parameter("stageId");
            team = request.parameter("teamId");
            date = request.parameter("date");
            gameweek = request.parameter("gameweek");
            if (date != null && !date.matches("\\d{4}-\\d{2}-\\d{2}")) {
                throw new DomainException("INVALID_INPUT", "date格式无效");
            }
            if (gameweek != null) {
                try {
                    int round = Integer.parseInt(gameweek);
                    if (round < 1 || round > 100) {
                        throw new NumberFormatException();
                    }
                } catch (NumberFormatException e) {
                    throw new DomainException("INVALID_INPUT", "gameweek范围无效");
                }
            }
        }
    }

    private static String required(ApiRequest r,String key) {
        String v=r.parameter(key);if(v==null||v.trim().isEmpty())throw new DomainException("INVALID_INPUT",key+"必填");return v;
    }
}
