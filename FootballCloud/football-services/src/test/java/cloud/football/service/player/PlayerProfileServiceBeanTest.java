package cloud.football.service.player;
import cloud.football.contracts.*;
import cloud.football.domain.DomainException;
import cloud.football.service.support.Json;
import java.util.*;
import java.lang.reflect.Field;
import org.junit.Test;
import static org.junit.Assert.*;
public class PlayerProfileServiceBeanTest {
 static ApiRequest req(String path){ApiRequest r=new ApiRequest();r.method="GET";r.path=path;r.requestId="profile-test";return r;}
 @Test public void fixedReleaseAndPartialSources()throws Exception{
  PlayerProfileServiceBean bean=new PlayerProfileServiceBean();Field f=PlayerProfileServiceBean.class.getDeclaredField("loader");f.setAccessible(true);
  f.set(bean,new PlayerProfileLoader(){@Override public Data load(ApiRequest r){Data d=new Data();d.sources.put("catalogPublicationId","cat");d.realRows.add(Json.map("id","r1","name","Real"));return d;}});
  com.fasterxml.jackson.databind.JsonNode data=Json.MAPPER.readTree(bean.handle(req("/player-profiles"),null).json).path("data");
  assertEquals(1,data.path("total").asInt());assertEquals("cat",data.path("sources").path("catalogPublicationId").asText());
  assertEquals("REAL",data.path("items").get(0).path("source").asText());
  ApiRequest post=req("/player-profiles");post.method="POST";try{bean.handle(post,null);fail();}catch(DomainException expected){}
 }
 @Test public void facadeRoutesProfilesBeforeCatalog()throws Exception{
  cloud.football.service.FootballFacade facade=new cloud.football.service.FootballFacade();
  Field identity=facade.getClass().getDeclaredField("identity");identity.setAccessible(true);identity.set(facade,new cloud.football.service.identity.IdentityServiceBean(){@Override public Actor resolve(String token){return null;}});
  Field publication=facade.getClass().getDeclaredField("publication");publication.setAccessible(true);publication.set(facade,new cloud.football.service.provenance.PublicationServiceBean(){@Override public void inject(ApiRequest r,Actor a){}});
  Field profiles=facade.getClass().getDeclaredField("playerProfiles");profiles.setAccessible(true);profiles.set(facade,new PlayerProfileServiceBean(){@Override public ApiResponse handle(ApiRequest r,Actor a){return Json.ok(r,Json.map("routed",true));}});
  assertTrue(Json.MAPPER.readTree(facade.execute(req("/player-profiles")).json).path("data").path("routed").asBoolean());
 }
 @Test public void detailKeepsUnmatchedSourcesSeparate()throws Exception{
  PlayerProfileLoader.Data d=new PlayerProfileLoader.Data();d.realRows.add(Json.map("id","r1","name","Same","realMetrics",Json.map("goals",0)));d.gameRows.add(Json.map("id","g1","name","Same","fcAttributes",Json.map("overallrating",80)));
  Map<String,Object> detail=new PlayerProfileLoader().detail(d,"r1");assertNull(detail.get("game"));assertNotNull(detail.get("real"));
  d.confirmedGameToReal.put("g1","r1");assertNotNull(new PlayerProfileLoader().detail(d,"g1").get("real"));
 }
}
