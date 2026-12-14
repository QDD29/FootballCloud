// 用途：提供球员分析及比较的数据聚合接口。
package cloud.football.service.analytics;

import cloud.football.contracts.*;
import cloud.football.domain.DomainException;
import cloud.football.persistence.catalog.CatalogRepository;
import cloud.football.persistence.real.RealRepository;
import cloud.football.persistence.real.RealPlayerSeason;
import cloud.football.persistence.provenance.PublicationRepository;
import cloud.football.persistence.provenance.ReleaseManifest;
import cloud.football.persistence.game.*;
import cloud.football.service.support.*;
import java.util.*;
import javax.ejb.*;

@Stateless @LocalBean
public class AnalyticsServiceBean implements DomainEndpoint {
    @EJB private CatalogRepository catalog;
    @EJB private RealRepository real;
    @EJB private GameRepository game;
    @EJB private PublicationRepository publications;

    /** Keep published PL passing data independent of the selected FPL season and all current metrics. */
    public Map<String,Object> archivedPassing(String playerId,String selectedSeason) {
        if(playerId==null || !playerId.startsWith("REAL:PL:PLAYER:") || selectedSeason==null)return null;
        Set<String> checked=new HashSet<>();
        for(ReleaseManifest release:publications.releases()){
            String pub=release.realPublicationId;
            // Live FPL releases contain match records only.
            if(pub==null || pub.startsWith("live-") || release.catalogPublicationId==null || !checked.add(pub))continue;
            SortedSet<String> seasons=new TreeSet<>(Comparator.reverseOrder());
            for(RealPlayerSeason row:real.playerSeasons(pub,playerId))
                if(row.seasonId!=null && row.seasonId.compareTo(selectedSeason)<0)seasons.add(row.seasonId);
            for(String season:seasons){
                for(AnalyticsPlayer player:load("REAL",pub,release.catalogPublicationId,season)){
                    if(!player.id.equals(playerId))continue;
                    Map<String,Object> metrics=new LinkedHashMap<>();
                    for(String key:Arrays.asList("plTotalPasses","plLeftSidePasses","plRightSidePasses",
                            "plPassesOwnHalf","plPassesOppositionHalf","plTouchesOppositionBox","plAppearances","plMinutes")){
                        AnalyticsPlayer.Cell cell=player.metrics.get(key);
                        if(cell!=null && cell.total!=null)metrics.put(key,cell.total);
                    }
                    if(metrics.keySet().containsAll(Arrays.asList("plTotalPasses","plLeftSidePasses","plRightSidePasses",
                            "plPassesOwnHalf","plPassesOppositionHalf"))){
                        return Json.map("seasonId",season,"publicationId",pub,"source","PL_R4","metrics",metrics);
                    }
                }
            }
        }
        return null;
    }
    /** Agent uses the same source-aligned accumulator as charts, preserving unknown cells. */
    public Map<String,Object> realFacts(String publication,String catalogPublication,String season,List<String> codes,boolean per90) {
        List<AnalyticsMetric> selected=new ArrayList<>();for(String code:codes){AnalyticsMetric m=AnalyticsMetric.require("REAL",code);if(per90&&!m.per90)throw new DomainException("UNSUPPORTED_METRIC",m.label+"不支持每90分钟");selected.add(m);}
        List<Object> rows=new ArrayList<>(),definitions=new ArrayList<>();for(AnalyticsMetric m:selected)definitions.add(m.view());
        for(AnalyticsPlayer p:load("REAL",publication,catalogPublication,season)){
            Map<String,Object> values=new LinkedHashMap<>(),coverage=new LinkedHashMap<>(),minutes=new LinkedHashMap<>();
            for(String code:Arrays.asList("minutes","plMinutes")){AnalyticsPlayer.Cell c=p.metrics.get(code);minutes.put(code,c==null?null:c.total);}
            for(AnalyticsMetric m:selected){AnalyticsPlayer.Cell c=p.metrics.get(m.code);values.put(m.code,c==null?null:c.value(per90));coverage.put(m.code,c==null?Json.map("quality","UNKNOWN","knownRows",0,"totalRows",0,"minutes",null):c.coverage(per90));}
            rows.add(Json.map("id",p.id,"name",p.name,"position",p.position,"teamIds",p.teamIds,"teamNames",p.teamNames,"values",values,"coverage",coverage,"sourceMinutes",minutes));
        }
        return Json.map("players",rows,"metrics",definitions,"realPublicationId",publication,"catalogPublicationId",catalogPublication,"seasonId",season,"valueMode",per90?"per90":"total");
    }
    /** Publication injection validates visibility on every request before this read-only cache is consulted. */
    private static final Map<String,List<AnalyticsPlayer>> CACHE=new LinkedHashMap<String,List<AnalyticsPlayer>>(8,.75f,true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String,List<AnalyticsPlayer>> eldest){return size()>4;}
    };
    @Override public ApiResponse handle(ApiRequest request,Actor actor) {
        Requests.method(request,"GET");
        if(!"/analytics/players".equals(request.path)&&!"/analytics/metrics".equals(request.path))throw new DomainException("NOT_FOUND","分析接口不存在");
        String domain=required(request,"domain");if(!"REAL".equals(domain)&&!"GAME".equals(domain))throw new DomainException("INVALID_INPUT","domain须为REAL或GAME");
        String season="REAL".equals(domain)?required(request,"seasonId"):null;
        String version=required(request,"REAL".equals(domain)?"realPublicationId":"snapshotId");
        String catalogVersion="REAL".equals(domain)?required(request,"catalogPublicationId"):null;
        List<AnalyticsPlayer> players=load(domain,version,catalogVersion,season);
        Map<String,Object> data=Json.map("domain",domain,"version",version,"metrics",metricViews(domain,players));
        data.put("REAL".equals(domain)?"seasonId":"snapshotId","REAL".equals(domain)?season:version);
        if("REAL".equals(domain))data.put("catalogPublicationId",catalogVersion);
        if("/analytics/players".equals(request.path)) {
            appendProjection(request, domain, players, data);
        }
        return Json.ok(request,data,Json.map("version",version,"cachePolicy","immutable-published-version-lru-4"),Collections.emptyList());
    }
    private static void appendProjection(ApiRequest request, String domain, List<AnalyticsPlayer> players,
                                         Map<String, Object> data) {
        ProjectionQuery query = new ProjectionQuery(request, domain);
        data.putAll(AnalyticsProjection.project(players, domain, query.axes, query.per90, query.minMinutes,
            query.position, query.team));
        data.put("valueMode", query.mode);
        List<Map<String, Object>> selected = new ArrayList<>();
        for (AnalyticsMetric axis : query.axes) {
            selected.add(axis.view());
        }
        data.put("axes", selected);
    }

    private static final class ProjectionQuery {
        final String mode, position, team;
        final boolean per90;
        final int minMinutes;
        final List<AnalyticsMetric> axes;

        ProjectionQuery(ApiRequest request, String domain) {
            String suppliedMode = request.parameter("valueMode");
            mode = suppliedMode == null ? "total" : suppliedMode;
            if (!"total".equals(mode) && !"per90".equals(mode)) {
                throw new DomainException("INVALID_INPUT", "valueMode无效");
            }
            per90 = "per90".equals(mode);
            boolean realDomain = "REAL".equals(domain);
            if (per90 && !realDomain) {
                throw new DomainException("INVALID_INPUT", "FC能力值不支持每90分钟");
            }
            minMinutes = Requests.integer(request, "minMinutes", realDomain ? 900 : 0, 0, 20000);
            if (!realDomain && minMinutes != 0) {
                throw new DomainException("INVALID_INPUT", "FC能力没有现实出场分钟阈值");
            }
            position = trim(request.parameter("position"));
            team = trim(request.parameter("teamId"));
            if (position != null && !Arrays.asList("GKP", "DEF", "MID", "FWD", "UNKNOWN").contains(position)) {
                throw new DomainException("INVALID_INPUT", "position无效");
            }
            if (team != null && !team.startsWith(realDomain ? "REAL:" : "GAME:FC26:TEAM:")) {
                throw new DomainException("INVALID_INPUT", "球队ID与分析数据域不一致");
            }
            axes = new ArrayList<>();
            axes.add(AnalyticsMetric.require(domain, required(request, "x")));
            axes.add(AnalyticsMetric.require(domain, required(request, "y")));
            String optionalAxis = trim(request.parameter("z"));
            if (optionalAxis != null) {
                axes.add(AnalyticsMetric.require(domain, optionalAxis));
            }
            for (AnalyticsMetric metric : axes) {
                if (per90 && !metric.per90) {
                    throw new DomainException("UNSUPPORTED_METRIC", metric.label + "不支持每90分钟");
                }
            }
        }
    }
    private List<AnalyticsPlayer> load(String domain,String version,String catalogVersion,String season) {
        if("GAME".equals(domain)) {
            GameSnapshot snapshot=game.snapshot(version);if(snapshot==null||!"READY".equals(snapshot.status))throw new DomainException("NOT_FOUND","游戏快照不存在或未就绪");
        }
        String key=domain+"|"+version+"|"+catalogVersion+"|"+season;
        synchronized(CACHE) {
            List<AnalyticsPlayer> found=CACHE.get(key);if(found!=null)return found;
            List<AnalyticsPlayer> loaded="REAL".equals(domain)?RealAnalyticsLoader.load(catalog,real,version,catalogVersion,season):GameAnalyticsLoader.load(game,version);
            CACHE.put(key,loaded);return loaded;
        }
    }
    private static List<Map<String,Object>> metricViews(String domain,List<AnalyticsPlayer> players) {
        List<Map<String,Object>> result=new ArrayList<>();
        for(AnalyticsMetric metric:AnalyticsMetric.metrics(domain)) {
            int known=0;for(AnalyticsPlayer player:players){AnalyticsPlayer.Cell value=player.metrics.get(metric.code);if(value!=null&&value.total!=null)known++;}
            Map<String,Object> view=metric.view();view.put("availability",known==0?"NOT_PROVIDED":"AVAILABLE");view.put("availablePlayers",known);result.add(view);
        }
        return result;
    }
    private static String required(ApiRequest request,String key){String value=trim(request.parameter(key));if(value==null)throw new DomainException("INVALID_INPUT",key+"必填");return value;}
    private static String trim(String value){return value==null||value.trim().isEmpty()?null:value.trim();}
}
