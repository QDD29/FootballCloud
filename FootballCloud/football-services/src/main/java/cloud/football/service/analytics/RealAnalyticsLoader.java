package cloud.football.service.analytics;

import cloud.football.domain.DomainException;
import cloud.football.ingestion.real.RealIds;
import cloud.football.persistence.catalog.*;
import cloud.football.persistence.real.*;
import cloud.football.service.catalog.CatalogSearch;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.*;

/** Loads each published source once, computes source-aligned denominators, then detaches the read model. */
final class RealAnalyticsLoader {
    private RealAnalyticsLoader() { }
    static List<AnalyticsPlayer> load(CatalogRepository catalog,RealRepository real,String publication,String catalogPublication,String season) {
        if(catalog.entry(catalogPublication,season,"SEASON")==null)return Collections.emptyList();
        Map<String,Builder> players=new LinkedHashMap<>();Map<String,String> teams=new HashMap<>();
        for(CatalogEntry team:catalog.entries(catalogPublication,"TEAM",season,null,0,Integer.MAX_VALUE))teams.put(team.publicId,team.name);
        for(CatalogEntry player:catalog.entries(catalogPublication,"PLAYER",null,null,0,Integer.MAX_VALUE))
            if(player.publicId.startsWith("REAL:PL:PLAYER:"))players.put(player.publicId,new Builder(player));
        for(CatalogMembership member:catalog.allMemberships(catalogPublication)) {
            Builder player=players.get(member.playerId);
            if(player!=null&&season.equals(member.seasonId)&&CatalogSearch.actualMembership(member)&&teams.containsKey(member.teamId))
                player.teams.put(member.teamId,teams.get(member.teamId));
        }
        for(RealPlayerMatch row:real.allPlayerMatches(publication)) {
            Builder player=players.get(row.playerId);if(player==null)continue;
            JsonNode raw=parse(row.rawJson);BigDecimal minutes=number(row.minutes);
            for(AnalyticsMetric metric:AnalyticsMetric.metrics("REAL"))if("FPL_R2".equals(metric.source))
                player.add(metric,fpl(row,raw,metric),minutes);
        }
        for(RealPlayerSeason row:real.allPlayerSeasons(publication,season)) {
            Builder player=players.get(row.playerId);if(player==null)continue;
            JsonNode raw=parse(row.rawJson);BigDecimal minutes=number(row.timePlayed);
            for(AnalyticsMetric metric:AnalyticsMetric.metrics("REAL"))if("PL_R4".equals(metric.source)) {
                BigDecimal value;
                switch(metric.code){case "plGoals":value=number(row.plGoals);break;case "plGoalAssists":value=number(row.plGoalAssists);break;
                    case "plAppearances":value=number(row.appearances);break;case "plMinutes":value=minutes;break;default:value=numeric(raw,metric.rawCode);}
                player.add(metric,value,minutes);
            }
        }
        List<AnalyticsPlayer> result=new ArrayList<>();for(Builder player:players.values())result.add(player.freeze());
        return Collections.unmodifiableList(result);
    }
    private static BigDecimal fpl(RealPlayerMatch row,JsonNode raw,AnalyticsMetric metric) {
        switch(metric.code) {
            case "appearancesMinutesPositive":return row.minutes==null?null:BigDecimal.valueOf(row.minutes>0?1:0);
            case "minutes":return number(row.minutes);case "goals":return number(row.goals);case "fplAssists":return number(row.fplAssists);
            case "starts":return number(row.starts);case "ownGoals":return number(row.ownGoals);case "yellowCards":return number(row.yellowCards);
            case "redCards":return number(row.redCards);case "saves":return number(row.saves);case "fplCleanSheets":return number(row.fplCleanSheets);
            default:return numeric(raw,metric.rawCode);
        }
    }
    static JsonNode parse(String json) {
        if(json==null)return Json.MAPPER.createObjectNode();
        try{JsonNode node=Json.MAPPER.readTree(json);if(node==null||!node.isObject())throw new IllegalArgumentException();return node;}
        catch(Exception ex){throw new DomainException("DATASET_INVALID","分析来源记录无法解析");}
    }
    static BigDecimal numeric(JsonNode row,String field) {
        String value=row.path(field).asText("").trim();if(value.isEmpty())return null;
        try{return new BigDecimal(value);}catch(NumberFormatException ex){throw new DomainException("DATASET_INVALID","分析来源指标不是数值: "+field);}
    }
    private static BigDecimal number(Integer value){return value==null?null:BigDecimal.valueOf(value);}
    private static String position(String position) {
        if(position==null)return "UNKNOWN";
        switch(position.toUpperCase(Locale.ROOT)) {
            case "GKP":case "GK":case "GOALKEEPER":return "GKP";case "DEF":case "DEFENDER":return "DEF";
            case "MID":case "MIDFIELDER":return "MID";case "FWD":case "FORWARD":return "FWD";default:return "UNKNOWN";
        }
    }
    private static final class Builder {
        final String id,name,position;final Map<String,String> teams=new LinkedHashMap<>();
        final Map<String,AnalyticsPlayer.Accumulator> metrics=new LinkedHashMap<>();
        Builder(CatalogEntry player) {id=player.publicId;name=player.name;position=position(player.position);}
        void add(AnalyticsMetric metric,BigDecimal value,BigDecimal minutes){metrics.computeIfAbsent(metric.code,k->new AnalyticsPlayer.Accumulator()).add(value,minutes);}
        AnalyticsPlayer freeze() {
            Map<String,AnalyticsPlayer.Cell> frozen=new LinkedHashMap<>();for(Map.Entry<String,AnalyticsPlayer.Accumulator> metric:metrics.entrySet())frozen.put(metric.getKey(),metric.getValue().freeze());
            AnalyticsPlayer.Cell minutes=frozen.get("minutes");String source="FPL_R2";
            if(minutes==null||minutes.total==null){minutes=frozen.get("plMinutes");source="PL_R4";}
            return new AnalyticsPlayer(id,name,position,teams,minutes==null?null:minutes.total,source,frozen);
        }
    }
}
