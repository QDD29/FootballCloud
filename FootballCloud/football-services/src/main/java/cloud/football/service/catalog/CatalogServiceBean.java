// 用途：查询比赛、球队、球员及关联目录。
package cloud.football.service.catalog;

import cloud.football.contracts.Actor;
import cloud.football.contracts.ApiRequest;
import cloud.football.contracts.ApiResponse;
import cloud.football.domain.DomainException;
import cloud.football.persistence.catalog.CatalogEntry;
import cloud.football.persistence.catalog.CatalogMembership;
import cloud.football.persistence.catalog.CatalogRepository;
import cloud.football.persistence.real.RealRepository;
import cloud.football.ingestion.real.RealIds;
import cloud.football.service.real.PlayerStatisticsView;
import cloud.football.service.real.TeamStatisticsView;
import cloud.football.service.support.DomainEndpoint;
import cloud.football.service.support.Json;
import cloud.football.service.support.Requests;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.LinkedHashSet;
import java.nio.file.Path;
import javax.ejb.EJB;
import javax.ejb.LocalBean;
import javax.ejb.Stateless;

@Stateless @LocalBean
public class CatalogServiceBean implements DomainEndpoint {
    @EJB private CatalogRepository catalog;
    @EJB private RealRepository real;
    @EJB private CatalogImportService importer;
    public Map<String,Integer> importDirectory(Path root,String publicationId,String packageHash) {
        return importer.importDirectory(root,publicationId,packageHash);
    }

    public ApiResponse handle(ApiRequest request, Actor actor) {
        Requests.method(request,"GET");
        String pub=requiredPublication(request,"catalogPublicationId");
        int page=Requests.page(request),size=Requests.size(request),offset=(page-1)*size;
        String path=request.path;
        if("/competitions".equals(path)) {
            String scope=request.parameter("scope"),capability=request.parameter("capability");
            if(scope!=null&&!scope.equals("ALL")&&!scope.equals("REAL")&&!scope.equals("CATALOG"))
                throw new DomainException("INVALID_INPUT","scope无效");
            if(capability!=null&&!capabilities(null).containsKey(capability))
                throw new DomainException("INVALID_INPUT","capability无效");
            if(scope==null&&capability==null)return listing(request,catalog.entries(pub,"COMPETITION",null,null,offset,size),catalog.countEntries(pub,"COMPETITION",null,null),page,size);
            List<CatalogEntry> selected=new ArrayList<CatalogEntry>();
            for(CatalogEntry e:catalog.entries(pub,"COMPETITION",null,null,0,Integer.MAX_VALUE)) {
                if("REAL".equals(scope)&&!e.publicId.startsWith("REAL:"))continue;
                if("CATALOG".equals(scope)&&!e.publicId.startsWith("CATALOG:"))continue;
                if(capability!=null&&"NOT_PROVIDED".equals(capabilities(e).get(capability)))continue;
                selected.add(e);
            }
            int from=Math.min(selected.size(),offset),to=Math.min(selected.size(),from+size);
            return listing(request,selected.subList(from,to),selected.size(),page,size);
        }
        if("/seasons".equals(path)) {
            String competition=required(request,"competitionId");
            return listing(request,catalog.entries(pub,"SEASON",competition,null,offset,size),catalog.countEntries(pub,"SEASON",competition,null),page,size);
        }
        if("/stages".equals(path)) {
            String season=required(request,"seasonId");
            return listing(request,catalog.entries(pub,"STAGE",season,null,offset,size),catalog.countEntries(pub,"STAGE",season,null),page,size);
        }
        if("/teams".equals(path)) {
            String season=request.parameter("seasonId"),keyword=CatalogSearch.query(request);
            List<CatalogEntry> teams=catalog.entries(pub,"TEAM",season,null,0,Integer.MAX_VALUE);
            if(keyword!=null) {
                Set<String> players=CatalogSearch.matchingPlayerIds(catalog,pub,keyword),memberTeams=new LinkedHashSet<>();
                for(CatalogMembership member:catalog.allMemberships(pub))
                    if(players.contains(member.playerId)&&CatalogSearch.actualMembership(member)&&(season==null||season.equals(member.seasonId)))memberTeams.add(member.teamId);
                List<CatalogEntry> selected=new ArrayList<>();
                for(CatalogEntry team:teams)if(CatalogSearch.nameMatches(team,keyword)||memberTeams.contains(team.publicId))selected.add(team);
                teams=selected;
            }
            int from=Math.min(teams.size(),offset),to=Math.min(teams.size(),from+size);
            return listing(request,teams.subList(from,to),teams.size(),page,size);
        }
        if(path.matches("/teams/[^/]+/players")) {
            String id=path.substring(7,path.length()-8);
            if(catalog.entry(pub,id,"TEAM")==null) throw new DomainException("NOT_FOUND","球队不存在");
            String season=request.parameter("seasonId"),type=request.parameter("associationType");
            List<Map<String,Object>> list=new ArrayList<Map<String,Object>>();
            if("SEASON_ROSTER".equals(type)) {
                // A player appears once even when source snapshots, archives and historical appearances overlap.
                for(CatalogEntry player:catalog.players(pub,null,id,season,null,null,offset,size))
                    list.add(Json.map("player",entry(player),"associationType","SEASON_ROSTER"));
                return Json.ok(request,list,Json.map("page",page,"pageSize",size,"total",catalog.countPlayers(pub,null,id,season,null,null)),Collections.emptyList());
            }
            for(CatalogMembership member:catalog.membershipsByTeam(pub,id,season,type,offset,size)) {
                CatalogEntry player=catalog.entry(pub,member.playerId,"PLAYER");
                list.add(Json.map("player",player==null?null:entry(player),"associationType",member.associationType,
                    "observedAt",member.observedAt,"validFrom",member.validFrom,"validTo",member.validTo,
                    "evidenceRef",member.evidenceRef,"sourcePath",member.sourcePath,"logicalRow",member.logicalRow));
            }
            return Json.ok(request,list,Json.map("page",page,"pageSize",size,"total",catalog.countMembershipsByTeam(pub,id,season,type)),Collections.emptyList());
        }
        if(path.startsWith("/teams/") && path.indexOf('/',7)<0) {
            String id=path.substring(7); CatalogEntry team=catalog.entry(pub,id,"TEAM");
            if(team==null)throw new DomainException("NOT_FOUND","球队不存在");
            String season=request.parameter("seasonId");
            if(season!=null&&!season.equals(team.parentId))throw new DomainException("NOT_FOUND","该赛季无此球队");
            Map<String,Object> out=entry(team);String realPub=request.parameter("realPublicationId");
            if(pub.equals(realPub)&&catalog.entry(pub,team.parentId,"SEASON")!=null)out.put("statistics",TeamStatisticsView.overview(id,
                real.allMatches(realPub,team.parentId,RealIds.STAGE),real.teamSeasonStats(realPub,id)));
            else out.put("statistics",Json.map("availability","NOT_PROVIDED","reason","REAL_PUBLICATION_NOT_BOUND_TO_CATALOG"));
            return Json.ok(request,out);
        }
        if("/players".equals(path)) {
            return players(request,pub,page,size,offset);
        }
        if(path.startsWith("/players/") && path.indexOf('/',9)<0) {
            String id=path.substring(9); CatalogEntry player=catalog.entry(pub,id,"PLAYER");
            if(player==null)throw new DomainException("NOT_FOUND","球员不存在");
            Map<String,Object> output=entry(player);
            List<Map<String,Object>> memberships=new ArrayList<Map<String,Object>>();
            for(CatalogMembership m:catalog.membershipsByPlayer(pub,id))memberships.add(Json.map("teamId",m.teamId,"seasonId",m.seasonId,
                "associationType",m.associationType,"observedAt",m.observedAt,"validFrom",m.validFrom,"validTo",m.validTo,"evidenceRef",m.evidenceRef));
            output.put("memberships",memberships);
            return Json.ok(request,output);
        }
        throw new DomainException("NOT_FOUND","目录接口不存在");
    }
    private ApiResponse players(ApiRequest request,String pub,int page,int size,int offset) {
        String keyword=CatalogSearch.query(request),team=request.parameter("teamId"),season=request.parameter("seasonId"),
            competition=request.parameter("competitionId"),position=request.parameter("position");
        String sort=request.parameter("sort"),order=request.parameter("order");
        if(sort==null)sort="name";
        if(!java.util.Arrays.asList("name","team","goals","fplAssists","minutes","appearances","starts","yellowCards","redCards","saves","fplCleanSheets").contains(sort))
            throw new DomainException("INVALID_INPUT","球员排序字段无效");
        if(order==null)order="name".equals(sort)||"team".equals(sort)?"asc":"desc";
        if(!"asc".equals(order)&&!"desc".equals(order))throw new DomainException("INVALID_INPUT","排序方向无效");
        List<CatalogEntry> players=catalog.players(pub,null,team,season,competition,position,0,Integer.MAX_VALUE);
        Map<String,Set<String>> membership=CatalogSearch.teamIdsByPlayer(catalog.allMemberships(pub),season);
        Map<String,CatalogEntry> teams=new LinkedHashMap<>();Set<String> matchingTeams=new LinkedHashSet<>();
        for(CatalogEntry item:catalog.entries(pub,"TEAM",season,null,0,Integer.MAX_VALUE)) {
            teams.put(item.publicId,item);if(keyword!=null&&CatalogSearch.nameMatches(item,keyword))matchingTeams.add(item.publicId);
        }
        List<Map<String,Object>> selected=new ArrayList<>();
        String realPub=request.parameter("realPublicationId");
        Map<String,Map<String,Object>> totals=!pub.equals(realPub)?Collections.emptyMap():PlayerStatisticsView.groupedTotals(real.playerTotals(realPub));
        for(CatalogEntry player:players) {
            Set<String> teamIds=membership.getOrDefault(player.publicId,Collections.emptySet());boolean matched=keyword==null||CatalogSearch.nameMatches(player,keyword);
            for(String teamId:teamIds)if(matchingTeams.contains(teamId))matched=true;
            if(!matched)continue;
            Map<String,Object> out=entry(player);out.put("teamIds",teamIds);out.put("statistics",totals.get(player.publicId));
            List<String> teamNames=new ArrayList<>();for(String id:teamIds)if(teams.containsKey(id))teamNames.add(teams.get(id).name);
            Collections.sort(teamNames,String.CASE_INSENSITIVE_ORDER);out.put("teamNames",teamNames);selected.add(out);
        }
        final String field="appearances".equals(sort)?"appearancesMinutesPositive":sort;final boolean descending="desc".equals(order);
        selected.sort((a,b)->comparePlayers(a,b,field,descending));
        int from=Math.min(offset,selected.size()),to=Math.min(selected.size(),from+size);
        return Json.ok(request,selected.subList(from,to),Json.map("page",page,"pageSize",size,"total",selected.size(),"sort",sort,"order",order),Collections.emptyList());
    }
    @SuppressWarnings("unchecked")
    private static int comparePlayers(Map<String,Object> a,Map<String,Object> b,String field,boolean descending) {
        Object av,bv;
        if("name".equals(field)){av=a.get("name");bv=b.get("name");}
        else if("team".equals(field)){av=String.join(" / ",(List<String>)a.get("teamNames"));bv=String.join(" / ",(List<String>)b.get("teamNames"));}
        else {Map<String,Object> am=(Map<String,Object>)a.get("statistics"),bm=(Map<String,Object>)b.get("statistics");av=am==null?null:am.get(field);bv=bm==null?null:bm.get(field);}
        if(av==null&&bv!=null)return 1;if(av!=null&&bv==null)return -1;
        int compare=av==null?0:av instanceof Number?Double.compare(((Number)av).doubleValue(),((Number)bv).doubleValue()):av.toString().compareToIgnoreCase(bv.toString());
        if(descending)compare=-compare;
        if(compare==0)compare=a.get("name").toString().compareToIgnoreCase(b.get("name").toString());
        return compare!=0?compare:a.get("id").toString().compareTo(b.get("id").toString());
    }
    private ApiResponse listing(ApiRequest r,List<CatalogEntry> rows,long total,int page,int size) {
        List<Map<String,Object>> out=new ArrayList<Map<String,Object>>();
        for(CatalogEntry e:rows)out.add(entry(e));
        return Json.ok(r,out,Json.map("page",page,"pageSize",size,"total",total),Collections.emptyList());
    }
    private static Map<String,Object> entry(CatalogEntry e) {
        Map<String,Object> out=Json.map("id",e.publicId,"name",e.name,"kind",e.kind,"sourceId",e.sourceId,
            "parentId",e.parentId,"region",e.region,"type",e.type,"position",e.position,"nationality",e.nationality,
            "coverage",e.coverage,"standingsApplicable",e.standingsApplicable,"startDate",e.startDate,"endDate",e.endDate,
            "sourcePath",e.sourcePath,"logicalRow",e.logicalRow,"packageHash",e.packageHash);
        if("COMPETITION".equals(e.kind))out.put("capabilities",capabilities(e));
        return out;
    }
    private static Map<String,Object> capabilities(CatalogEntry e) {
        boolean full=e!=null&&"AVAILABLE".equals(e.coverage);
        String catalogCoverage=e==null?"AVAILABLE":e.coverage;
        return Json.map("catalog",catalogCoverage,"memberships",catalogCoverage,
            "fixtures",full?"AVAILABLE":"NOT_PROVIDED","standings",full?"AVAILABLE":"NOT_PROVIDED",
            "teamMatchStats",full?"AVAILABLE":"NOT_PROVIDED","playerMatchStats",full?"AVAILABLE":"NOT_PROVIDED",
            "gameAttributes","NOT_PROVIDED");
    }
    private static String required(ApiRequest r,String key) {
        String value=r.parameter(key);
        if(value==null||value.trim().isEmpty())throw new DomainException("INVALID_INPUT",key+"必填");
        return value;
    }
    public static String requiredPublication(ApiRequest r,String key) { return required(r,key); }

    /** Source observations only; caller must confirm initial simulated ownership. */
    public List<Map<String,Object>> simulationTeams(String publicationId) {
        List<Map<String,Object>> out=new ArrayList<Map<String,Object>>();
        for(CatalogEntry team:catalog.entries(publicationId,"TEAM",null,null,0,Integer.MAX_VALUE)) {
            CatalogEntry season=catalog.entry(publicationId,team.parentId,"SEASON");
            out.add(Json.map("id",team.publicId,"name",team.name,"leagueId",season==null?null:season.parentId,
                "seasonId",team.parentId));
        }
        return out;
    }
    public List<Map<String,Object>> simulationPlayers(String publicationId) {
        List<Map<String,Object>> out=new ArrayList<Map<String,Object>>();
        for(CatalogEntry player:catalog.entries(publicationId,"PLAYER",null,null,0,Integer.MAX_VALUE)) {
            List<CatalogMembership> memberships=catalog.membershipsByPlayer(publicationId,player.publicId);
            String team=null,kind=null,evidence=null;
            Set<String> candidateTeams=new LinkedHashSet<String>();
            CatalogMembership best=null;
            for(CatalogMembership m:memberships) {
                if("SEASON_ASSOCIATION".equals(m.associationType)||"SOURCE_GROUPING".equals(m.associationType)) {
                    candidateTeams.add(m.teamId);
                    if(best==null||"SEASON_ASSOCIATION".equals(m.associationType))best=m;
                }
            }
            if(candidateTeams.size()==1 && best!=null) {
                team=best.teamId;kind=best.associationType;evidence=best.evidenceRef;
            } else if(candidateTeams.size()>1) {
                kind="PENDING_REVIEW";
            }
            out.add(Json.map("id",player.publicId,"displayName",player.name,"teamId",team,
                "associationType",kind,"evidenceRef",evidence));
        }
        return out;
    }
    public boolean exists(String publicationId,String type,String id) {
        if("MATCH".equals(type))return real.match(publicationId,id)!=null;
        if("TEAM".equals(type)||"PLAYER".equals(type))return catalog.entry(publicationId,id,type)!=null;
        return false;
    }
    public boolean realPlayerExists(String publicationId,String realPlayerId) {
        return catalog.entry(publicationId,realPlayerId,"PLAYER")!=null;
    }
}
