package cloud.football.service.provenance;
import cloud.football.ingestion.real.FplSnapshot;import com.fasterxml.jackson.databind.*;import com.fasterxml.jackson.databind.node.*;import org.junit.*;import static org.junit.Assert.*;import java.util.*;
/** Opt-in, read-only official-source probe; one player is sampled, not a complete sync acceptance. */
public class FplLiveContractTest {
 @Test public void officialSourceMatchesAdapterContract()throws Exception{
  Assume.assumeTrue("NOT_RUN: set -Dfpl.live=true to probe the official endpoint",Boolean.getBoolean("fpl.live"));FplClient client=new FplClient();ObjectNode bootstrap=(ObjectNode)client.get("bootstrap-static/");JsonNode fixtures=client.get("fixtures/");assertEquals(20,bootstrap.path("teams").size());assertTrue(bootstrap.path("elements").size()>100);
  JsonNode player=bootstrap.path("elements").get(0);Map<Integer,JsonNode> histories=new HashMap<>();histories.put(player.path("id").asInt(),client.get("element-summary/"+player.path("id").asInt()+"/"));bootstrap.putArray("elements").add(player);ObjectNode snapshot=FplSnapshot.assemble(bootstrap,fixtures,histories);assertTrue(snapshot.path("matches").size()>0);assertEquals(1,snapshot.path("players").size());
 }
}
