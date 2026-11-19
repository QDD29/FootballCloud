package cloud.football.service.analytics;

import cloud.football.contracts.*;
import cloud.football.domain.DomainException;
import cloud.football.persistence.catalog.*;
import cloud.football.persistence.real.*;
import cloud.football.persistence.game.*;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import java.lang.reflect.Field;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class AnalyticsServiceBeanTest {
    @Test public void cacheIsolatedByVersionReturnsDetachedCohortAcrossAxisChanges() throws Exception {
        AnalyticsServiceBean service=new AnalyticsServiceBean();Real real=new Real();set(service,"real",real);set(service,"catalog",new Catalog());
        ApiRequest request=realRequest();JsonNode first=Json.MAPPER.readTree(service.handle(request,null).json);
        assertEquals(1,first.path("data").path("summary").path("valid").asInt());assertEquals(1,real.loads);
        request.query.put("x","fplAssists");service.handle(request,null);assertEquals(1,real.loads);
        request.query.put("realPublicationId",UUID.randomUUID().toString());request.query.put("catalogPublicationId",request.parameter("realPublicationId"));
        service.handle(request,null);assertEquals(2,real.loads);
    }
    @Test public void emptyColumnsAreReportedUnavailableAndPer90ModesAreValidated() throws Exception {
        AnalyticsServiceBean service=new AnalyticsServiceBean();set(service,"real",new Real());set(service,"catalog",new Catalog());ApiRequest request=realRequest();request.path="/analytics/metrics";
        JsonNode metrics=Json.MAPPER.readTree(service.handle(request,null).json).path("data").path("metrics");
        boolean checked=false;for(JsonNode metric:metrics)if("expectedGoals".equals(metric.path("code").asText())) {
            assertEquals("NOT_PROVIDED",metric.path("availability").asText());assertEquals(0,metric.path("availablePlayers").asInt());checked=true;
        }assertTrue(checked);
        request.path="/analytics/players";request.query.put("valueMode","per90");request.query.put("x","minutes");
        try{service.handle(request,null);fail("minutes cannot be converted to a per90 performance metric");}catch(DomainException ex){assertEquals("UNSUPPORTED_METRIC",ex.code);}
    }
    @Test public void sameAxesAreAllowedForDistributionButUnapprovedAndCrossDomainFieldsFail() throws Exception {
        AnalyticsServiceBean service=new AnalyticsServiceBean();set(service,"real",new Real());set(service,"catalog",new Catalog());ApiRequest request=realRequest();request.query.put("y","goals");
        assertEquals(200,service.handle(request,null).status);request.query.put("x","overallrating");
        try{service.handle(request,null);fail("FC must not enter real metric axes");}catch(DomainException ex){assertEquals("UNSUPPORTED_METRIC",ex.code);}
    }
    @Test public void versionCacheHasBoundedCapacityAndEvictsOldCohorts() throws Exception {
        AnalyticsServiceBean service=new AnalyticsServiceBean();Real real=new Real();set(service,"real",real);set(service,"catalog",new Catalog());
        ApiRequest first=realRequest();service.handle(first,null);
        for(int i=0;i<5;i++)service.handle(realRequest(),null);
        assertEquals(6,real.loads);service.handle(first,null);assertEquals(7,real.loads);
    }
    private static ApiRequest realRequest(){ApiRequest r=new ApiRequest();r.method="GET";r.path="/analytics/players";r.query.put("domain","REAL");r.query.put("seasonId","REAL:PL:SEASON:2025-26");r.query.put("realPublicationId",UUID.randomUUID().toString());r.query.put("catalogPublicationId",r.parameter("realPublicationId"));r.query.put("x","goals");r.query.put("y","fplAssists");r.query.put("minMinutes","0");return r;}
    private static void set(Object bean,String field,Object value) throws Exception{Field f=bean.getClass().getDeclaredField(field);f.setAccessible(true);f.set(bean,value);}
    private static final class Catalog extends CatalogRepository {
        @Override public CatalogEntry entry(String pub,String id,String kind){if(!"SEASON".equals(kind)||!"REAL:PL:SEASON:2025-26".equals(id))return null;CatalogEntry e=new CatalogEntry();e.publicId=id;return e;}
        @Override public List<CatalogEntry> entries(String pub,String kind,String parent,String q,int start,int limit){if(!"PLAYER".equals(kind))return Collections.emptyList();CatalogEntry e=new CatalogEntry();e.publicId="REAL:PL:PLAYER:1";e.name="Player";e.position="MID";return Arrays.asList(e);}
        @Override public List<CatalogMembership> allMemberships(String pub){return Collections.emptyList();}
    }
    private static final class Real extends RealRepository {
        int loads;
        @Override public List<RealPlayerMatch> allPlayerMatches(String pub){loads++;RealPlayerMatch s=new RealPlayerMatch();s.playerId="REAL:PL:PLAYER:1";s.minutes=90;s.goals=1;s.fplAssists=2;s.rawJson="{}";return Arrays.asList(s);}
        @Override public List<RealPlayerSeason> allPlayerSeasons(String pub,String season){return Collections.emptyList();}
    }
}
