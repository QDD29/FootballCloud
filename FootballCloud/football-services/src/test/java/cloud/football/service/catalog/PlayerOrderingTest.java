package cloud.football.service.catalog;

import cloud.football.contracts.*;
import cloud.football.persistence.catalog.*;
import cloud.football.persistence.real.*;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import java.lang.reflect.Field;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class PlayerOrderingTest {
    @Test public void playerNumbersSortGloballyBeforeTakingRequestedPageAndUnknownIsLast() throws Exception {
        CatalogServiceBean service=service();ApiRequest request=request();request.query.put("sort","goals");request.query.put("pageSize","1");
        JsonNode first=Json.MAPPER.readTree(service.handle(request,null).json);assertEquals("Zulu",first.path("data").get(0).path("name").asText());
        request.query.put("page","2");JsonNode second=Json.MAPPER.readTree(service.handle(request,null).json);
        assertEquals("Alpha",second.path("data").get(0).path("name").asText());assertEquals(3,second.path("meta").path("total").asInt());
        request.query.put("order","asc");request.query.put("page","3");JsonNode unknown=Json.MAPPER.readTree(service.handle(request,null).json);
        assertEquals("Missing",unknown.path("data").get(0).path("name").asText());
    }
    @Test public void oldCatalogNeverBorrowsActiveRealStatistics() throws Exception {
        CatalogServiceBean service=service();ApiRequest request=request();request.query.put("realPublicationId","OTHER");
        JsonNode result=Json.MAPPER.readTree(service.handle(request,null).json);assertTrue(result.path("data").get(0).path("statistics").isNull());
    }
    private static ApiRequest request() {ApiRequest r=new ApiRequest();r.method="GET";r.path="/players";r.query.put("catalogPublicationId","PUB");r.query.put("realPublicationId","PUB");return r;}
    private static CatalogServiceBean service() throws Exception {CatalogServiceBean s=new CatalogServiceBean();set(s,"catalog",new MemoryCatalog());set(s,"real",new MemoryReal());return s;}
    private static void set(Object target,String name,Object value) throws Exception {Field f=target.getClass().getDeclaredField(name);f.setAccessible(true);f.set(target,value);}
    private static final class MemoryCatalog extends CatalogRepository {
        @Override public List<CatalogEntry> players(String p,String q,String team,String season,String competition,String position,int offset,int size) {
            assertEquals(0,offset);List<CatalogEntry> out=new ArrayList<>();for(String name:Arrays.asList("Alpha","Missing","Zulu")){CatalogEntry e=new CatalogEntry();e.kind="PLAYER";e.name=name;e.publicId=name;out.add(e);}return out;
        }
        @Override public List<CatalogEntry> entries(String p,String kind,String parent,String q,int offset,int size){return Collections.emptyList();}
        @Override public List<CatalogMembership> allMemberships(String p){return Collections.emptyList();}
    }
    private static final class MemoryReal extends RealRepository {
        @Override public List<Object[]> playerTotals(String p) {assertEquals("PUB",p);return Arrays.asList(
            new Object[]{"Alpha",90L,1L,0L,1L,0L,0L,0L,0L,1L,1L},new Object[]{"Zulu",90L,9L,0L,1L,0L,0L,0L,0L,1L,1L});}
    }
}
