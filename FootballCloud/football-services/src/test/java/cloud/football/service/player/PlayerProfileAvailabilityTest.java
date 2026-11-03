package cloud.football.service.player;

import cloud.football.contracts.ApiRequest;
import cloud.football.service.provenance.PublicationServiceBean;
import cloud.football.service.support.Json;
import java.lang.reflect.Field;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;

public class PlayerProfileAvailabilityTest {
 @Test public void failedRealReadKeepsGameAndDoesNotExposeException()throws Exception {
  PlayerProfileLoader loader=new PlayerProfileLoader(){
   @Override protected void loadReal(Data data,ApiRequest request){data.realRows.add(Json.map("id","incomplete"));throw new IllegalStateException("private database connection string");}
   @Override protected void loadGame(Data data,ApiRequest request){data.gameRows.add(Json.map("id","g1","name","FC player"));}
  };
  Field f=PlayerProfileLoader.class.getDeclaredField("publication");f.setAccessible(true);
  f.set(loader,new PublicationServiceBean(){@Override public Map<String,Object> resolveProfileSources(ApiRequest request){request.query.put("catalogPublicationId","cat");request.query.put("gameSnapshotId","snap");return Json.map("catalogPublicationId","cat","gameSnapshotId","snap");}});
  ApiRequest request=new ApiRequest();request.path="/player-profiles";
  PlayerProfileLoader.Data data=loader.load(request);
  assertEquals("ERROR",data.availability.get("REAL"));assertEquals("AVAILABLE",data.availability.get("GAME"));
  assertTrue(data.realRows.isEmpty());assertEquals(1,data.gameRows.size());
  assertFalse(Json.MAPPER.writeValueAsString(data.errors).contains("private database"));
  assertNotNull(loader.detail(data,"g1").get("errors"));
 }
}
