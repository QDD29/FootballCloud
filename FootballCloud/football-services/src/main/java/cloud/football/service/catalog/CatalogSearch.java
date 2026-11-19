package cloud.football.service.catalog;

import cloud.football.contracts.ApiRequest;
import cloud.football.persistence.catalog.*;
import java.util.*;

/** Search-only aliases and source-backed season membership; never infers identity or ownership. */
public final class CatalogSearch {
    private static final Map<String,String> TEAM_ALIASES=new LinkedHashMap<>();
    static {
        TEAM_ALIASES.put("Arsenal","阿森纳 枪手");TEAM_ALIASES.put("Aston Villa","阿斯顿维拉 维拉");
        TEAM_ALIASES.put("Bournemouth","伯恩茅斯");TEAM_ALIASES.put("Brentford","布伦特福德");
        TEAM_ALIASES.put("Brighton","布莱顿");TEAM_ALIASES.put("Burnley","伯恩利");
        TEAM_ALIASES.put("Chelsea","切尔西 蓝军");TEAM_ALIASES.put("Crystal Palace","水晶宫");
        TEAM_ALIASES.put("Everton","埃弗顿");TEAM_ALIASES.put("Fulham","富勒姆");
        TEAM_ALIASES.put("Leeds","利兹联 利兹");TEAM_ALIASES.put("Liverpool","利物浦 红军");
        TEAM_ALIASES.put("Manchester City","曼城 曼彻斯特城 Man City");
        TEAM_ALIASES.put("Manchester United","曼联 曼彻斯特联 Man Utd");
        TEAM_ALIASES.put("Man City","曼城 曼彻斯特城 Manchester City");TEAM_ALIASES.put("Man Utd","曼联 曼彻斯特联 Manchester United");
        TEAM_ALIASES.put("Newcastle","纽卡斯尔 纽卡");TEAM_ALIASES.put("Nottingham Forest","诺丁汉森林 森林");
        TEAM_ALIASES.put("Sunderland","桑德兰");TEAM_ALIASES.put("Tottenham","热刺 托特纳姆");
        TEAM_ALIASES.put("West Ham","西汉姆联 西汉姆");TEAM_ALIASES.put("Wolverhampton","狼队 Wolves");
        TEAM_ALIASES.put("Wolves","狼队 Wolverhampton");TEAM_ALIASES.put("Spurs","热刺 托特纳姆 Tottenham");
    }
    private CatalogSearch() { }
    public static String query(ApiRequest request) {
        String value=request.parameter("q");if(value==null)value=request.parameter("keyword");
        return value==null||value.trim().isEmpty()?null:value.trim();
    }
    public static boolean nameMatches(CatalogEntry entry,String query) {
        if(query==null)return true;
        String name=PlayerSearchAliases.normalize(entry.name),term=PlayerSearchAliases.normalize(query);
        if(term.isEmpty())return false;
        if(name.contains(term)||PlayerSearchAliases.normalize(entry.publicId).equals(term))return true;
        if("PLAYER".equals(entry.kind))return PlayerSearchAliases.matches(entry.publicId,query);
        if("TEAM".equals(entry.kind))for(Map.Entry<String,String> alias:TEAM_ALIASES.entrySet())
            if(name.contains(PlayerSearchAliases.normalize(alias.getKey()))
                    &&PlayerSearchAliases.normalize(alias.getValue()).contains(term))return true;
        return false;
    }
    public static boolean actualMembership(CatalogMembership member) {
        return "MATCH_APPEARANCE".equals(member.associationType)||"SEASON_ASSOCIATION".equals(member.associationType)||"SEASON_ROSTER".equals(member.associationType);
    }
    public static Set<String> matchingPlayerIds(CatalogRepository catalog,String pub,String query) {
        Set<String> ids=new LinkedHashSet<>();
        for(CatalogEntry player:catalog.entries(pub,"PLAYER",null,null,0,Integer.MAX_VALUE))
            if(nameMatches(player,query))ids.add(player.publicId);
        return ids;
    }
    public static Set<String> matchingPlayerOrTeamIds(CatalogRepository catalog,String pub,String query,String season) {
        Set<String> result=matchingPlayerIds(catalog,pub,query),teams=new HashSet<>();
        for(CatalogEntry team:catalog.entries(pub,"TEAM",season,null,0,Integer.MAX_VALUE))if(nameMatches(team,query))teams.add(team.publicId);
        if(!teams.isEmpty())for(CatalogMembership member:catalog.allMemberships(pub))
            if(actualMembership(member)&&teams.contains(member.teamId)&&(season==null||season.equals(member.seasonId)))result.add(member.playerId);
        return result;
    }
    public static Map<String,Set<String>> teamIdsByPlayer(List<CatalogMembership> memberships,String season) {
        Map<String,Set<String>> result=new HashMap<>();
        for(CatalogMembership member:memberships)if(actualMembership(member)&&(season==null||season.equals(member.seasonId)))
            result.computeIfAbsent(member.playerId,k->new LinkedHashSet<>()).add(member.teamId);
        return result;
    }
}
