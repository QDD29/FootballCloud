package cloud.football.service.real;

import cloud.football.contracts.*;
import cloud.football.persistence.catalog.*;
import cloud.football.persistence.real.*;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import java.lang.reflect.Field;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class RealSearchTest {
    @Test public void playerQueryMatchesOnlyActualAppearancesRatherThanEntireTeamSchedule() throws Exception {
        RealServiceBean service=service();ApiRequest request=request("/matches");request.query.put("q","Target");
        JsonNode json=Json.MAPPER.readTree(service.handle(request,null).json);
        assertEquals(1,json.path("meta").path("total").asInt());
        assertEquals("PLAYED",json.path("data").get(0).path("id").asText());
    }
    @Test public void leaderboardSearchRetainsGlobalPositionAndComputesDestinationPage() throws Exception {
        RealServiceBean service=service();ApiRequest request=request("/leaderboards");
        request.query.put("q","Target");request.query.put("metricDefinitionId","FPL_GOALS");request.query.put("seasonId","REAL:PL:SEASON:2025-26");request.query.put("pageSize","1");
        JsonNode json=Json.MAPPER.readTree(service.handle(request,null).json),entry=json.path("data").path("entries").get(0);
        assertEquals(2,entry.path("rank").asInt());assertEquals(2,entry.path("ordinal").asInt());assertEquals(2,entry.path("targetPage").asInt());
        assertEquals(1,json.path("meta").path("total").asInt());assertEquals(3,json.path("data").path("totalRanked").asInt());
    }
    private static ApiRequest request(String path) {
        ApiRequest r=new ApiRequest();r.method="GET";r.path=path;r.query.put("realPublicationId","PUB");r.query.put("catalogPublicationId","PUB");return r;
    }
    private static RealServiceBean service() throws Exception {
        RealServiceBean service=new RealServiceBean();set(service,"catalog",new MemoryCatalog());set(service,"real",new MemoryReal());return service;
    }
    private static void set(Object target,String name,Object value) throws Exception {Field field=target.getClass().getDeclaredField(name);field.setAccessible(true);field.set(target,value);}
    private static final class MemoryCatalog extends CatalogRepository {
        @Override public CatalogEntry entry(String pub,String id,String kind){if(!"SEASON".equals(kind)||!"REAL:PL:SEASON:2025-26".equals(id))return null;CatalogEntry e=new CatalogEntry();e.publicId=id;return e;}
        @Override public List<CatalogEntry> entries(String p,String kind,String parent,String q,int offset,int size) {
            if(!"PLAYER".equals(kind))return Collections.emptyList();
            List<CatalogEntry> out=new ArrayList<>();for(String id:Arrays.asList("Top","Target","Last")){CatalogEntry e=new CatalogEntry();e.kind="PLAYER";e.name=id;e.publicId=id;out.add(e);}return out;
        }
        @Override public List<CatalogMembership> allMemberships(String p){return Collections.emptyList();}
    }
    private static final class MemoryReal extends RealRepository {
        @Override public List<String> appearedMatches(String p,List<String> ids){assertEquals(Arrays.asList("Target"),ids);return Arrays.asList("PLAYED");}
        @Override public List<RealMatch> matches(String p,String season,String stage,String team,String date,String week,int offset,int limit) {
            List<RealMatch> out=new ArrayList<>();for(String id:Arrays.asList("PLAYED","ZERO_MINUTES")){RealMatch m=new RealMatch();m.publicId=id;m.homeTeamId="HOME";m.awayTeamId="AWAY";m.rawJson="{}";out.add(m);}return out;
        }
        @Override public List<RealPlayerMatch> allPlayerMatches(String p) {
            List<RealPlayerMatch> out=new ArrayList<>();int value=3;for(String id:Arrays.asList("Top","Target","Last")){RealPlayerMatch m=new RealPlayerMatch();m.playerId=id;m.goals=value--;out.add(m);}return out;
        }
    }
}
