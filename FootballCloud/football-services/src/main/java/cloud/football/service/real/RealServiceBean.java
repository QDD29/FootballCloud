// 用途：提供英超赛程、榜单和逐场统计。
package cloud.football.service.real;

import cloud.football.contracts.Actor;
import cloud.football.contracts.ApiRequest;
import cloud.football.contracts.ApiResponse;
import cloud.football.domain.DomainException;
import cloud.football.domain.real.StandingsCalculator;
import cloud.football.ingestion.real.RealIds;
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
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.nio.file.Path;
import javax.ejb.EJB;
import javax.ejb.LocalBean;
import javax.ejb.Stateless;

@Stateless @LocalBean
public class RealServiceBean implements DomainEndpoint {
    @EJB private RealRepository real;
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
        String season=r.parameter("seasonId"),stage=r.parameter("stageId"),team=r.parameter("teamId"),date=r.parameter("date"),gw=r.parameter("gameweek");
        if(date!=null && !date.matches("\\d{4}-\\d{2}-\\d{2}"))throw new DomainException("INVALID_INPUT","date格式无效");
        if(gw!=null)try{int n=Integer.parseInt(gw);if(n<1||n>100)throw new NumberFormatException();}catch(NumberFormatException e){throw new DomainException("INVALID_INPUT","gameweek范围无效");}
        List<Map<String,Object>> list=new ArrayList<Map<String,Object>>();
        String query=CatalogSearch.query(r);
        if(query==null) {
            for(RealMatch m:real.matches(pub,season,stage,team,date,gw,(page-1)*size,size))list.add(matchMap(m));
            return Json.ok(r,list,Json.map("page",page,"pageSize",size,"total",real.countMatches(pub,season,stage,team,date,gw)),Collections.emptyList());
        }
        String catalogPub=required(r,"catalogPublicationId");
        List<String> playerIds=new ArrayList<>(CatalogSearch.matchingPlayerIds(catalog,catalogPub,query));
        java.util.Set<String> played=new java.util.HashSet<>(real.appearedMatches(pub,playerIds));
        java.util.Set<String> teamIds=new java.util.HashSet<>();
        for(CatalogEntry entry:catalog.entries(catalogPub,"TEAM",season,null,0,Integer.MAX_VALUE))if(CatalogSearch.nameMatches(entry,query))teamIds.add(entry.publicId);
        List<RealMatch> selected=new ArrayList<>();
        for(RealMatch match:real.matches(pub,season,stage,team,date,gw,0,Integer.MAX_VALUE))
            if(played.contains(match.publicId)||teamIds.contains(match.homeTeamId)||teamIds.contains(match.awayTeamId)
                ||match.kickoffUtc!=null&&match.kickoffUtc.startsWith(query))selected.add(match);
        int from=Math.min(selected.size(),(page-1)*size),to=Math.min(selected.size(),from+size);
        for(RealMatch match:selected.subList(from,to))list.add(matchMap(match));
        return Json.ok(r,list,Json.map("page",page,"pageSize",size,"total",selected.size()),Collections.emptyList());
    }
    private ApiResponse match(ApiRequest r,String pub,String id) {
        RealMatch m=real.match(pub,id);
        if(m==null)throw new DomainException("NOT_FOUND","比赛不存在");
        Map<String,Object> out=matchMap(m);
        List<Map<String,Object>> teams=new ArrayList<Map<String,Object>>();
        for(RealTeamMatch s:real.teamStats(pub,id))teams.add(Json.map("teamId",s.teamId,"venue",s.venue,
            "metrics",teamMetrics(s),"rawFields",parseRaw(s.rawJson),"sourcePath",s.sourcePath,"logicalRow",s.logicalRow));
        List<Map<String,Object>> players=new ArrayList<Map<String,Object>>();
        for(RealPlayerMatch s:real.matchPlayers(pub,id))players.add(playerMatchMap(s));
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
            Map<String,Object> row=playerMatchMap(s);
            PlayerStatisticsView.attachFixture(row,s,fixtures.get(s.matchId));
            matches.add(row);
        }
        List<Map<String,Object>> seasons=new ArrayList<Map<String,Object>>();
        for(RealPlayerSeason s:real.playerSeasons(pub,id))seasons.add(Json.map("seasonId",s.seasonId,"sourceGroupingTeamId",s.sourceGroupingTeamId,
            "plGoals",s.plGoals,"plGoalAssists",s.plGoalAssists,"appearances",s.appearances,"timePlayed",s.timePlayed,
            "rawFields",parseRaw(s.rawJson),"sourcePath",s.sourcePath,"logicalRow",s.logicalRow));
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
    private static Map<String,Object> matchMap(RealMatch m) {
        return Json.map("id",m.publicId,"seasonId",m.seasonId,"stageId",m.stageId,"homeTeamId",m.homeTeamId,
            "awayTeamId",m.awayTeamId,"kickoffUtc",m.kickoffUtc,"sourceGameweek",m.gameweek,"finished",m.finished,
            "homeGoals",m.homeGoals,"awayGoals",m.awayGoals,"rawFields",parseRaw(m.rawJson),
            "sourcePath",m.sourcePath,"logicalRow",m.logicalRow,
            "packageHash",m.packageHash);
    }
    private static Map<String,Object> playerMatchMap(RealPlayerMatch s) {
        return Json.map("playerId",s.playerId,"matchId",s.matchId,"sourceGroupingTeamId",s.sourceGroupingTeamId,
            "matchTeamId",s.matchTeamId,"attributionQuality",s.attributionQuality,"minutes",s.minutes,"starts",s.starts,
            "goals",s.goals,"fplAssists",s.fplAssists,"ownGoals",s.ownGoals,"yellowCards",s.yellowCards,
            "redCards",s.redCards,"saves",s.saves,"fplCleanSheets",s.fplCleanSheets,"fplElement",s.fplElement,
            "rawFields",parseRaw(s.rawJson),"sourcePath",s.sourcePath,"logicalRow",s.logicalRow);
    }
    private static Object parseRaw(String raw) {
        try{return Json.MAPPER.readTree(raw);}catch(Exception e){throw new DomainException("DATASET_INVALID","存储的来源记录无法解析");}
    }
    private static Map<String,Object> teamMetrics(RealTeamMatch stat) {
        JsonNode raw=(JsonNode)parseRaw(stat.rawJson);
        Map<String,Object> metrics=new LinkedHashMap<String,Object>();
        for(String code:new String[]{"possessionPercentage","totalScoringAtt","ontargetScoringAtt","totalPass",
                "accuratePass","totalTackle","expectedGoals","totalYelCard","totalRedCard","saves"}) {
            String value=raw.has(code)?raw.path(code).asText():null;
            BigDecimal number=null;
            if(value!=null&&!value.trim().isEmpty())try{number=new BigDecimal(value);}catch(NumberFormatException e){
                throw new DomainException("DATASET_INVALID","球队统计数值无效: "+code);
            }
            metrics.put(code,Json.map("value",number,"raw",value,"quality",number==null?"UNKNOWN":"AVAILABLE",
                "sourceDefinition","PL_R3","definitionVersion",stat.definitionVersion));
        }
        return metrics;
    }
    private static String required(ApiRequest r,String key) {
        String v=r.parameter(key);if(v==null||v.trim().isEmpty())throw new DomainException("INVALID_INPUT",key+"必填");return v;
    }
}
