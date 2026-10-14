package cloud.football.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import org.junit.Assume;
import org.junit.Test;
import static org.junit.Assert.*;

/** Run only against a deployed release: -Dfootball.api.baseUrl=http://host:port/context/api/v1 */
public class RealApiIT {
    private final ObjectMapper mapper=new ObjectMapper();
    @Test public void publishedRealMatchAndStandingsAreConsistent() throws Exception {
        String base=System.getProperty("football.api.baseUrl");
        Assume.assumeTrue("NOT_RUN: deployed API URL not supplied",base!=null&&!base.trim().isEmpty());
        JsonNode matches=get(base,"/matches?page=1&pageSize=1");
        assertTrue(matches.path("data").isArray());
        assertTrue("Published real fixture expected",matches.path("data").size()>0);
        String matchId=matches.path("data").get(0).path("id").asText();
        assertTrue(matchId.startsWith("REAL:PL:MATCH:"));
        JsonNode detail=get(base,"/matches/"+matchId);
        assertEquals(matchId,detail.path("data").path("id").asText());
        assertEquals(2,detail.path("data").path("teamStatistics").size());
        JsonNode standings=get(base,"/standings?seasonId=REAL:PL:SEASON:2025-26");
        assertEquals("AVAILABLE",standings.path("data").path("availability").asText());
        assertEquals(20,standings.path("data").path("entries").size());
    }
    private JsonNode get(String base,String path) throws Exception {
        HttpURLConnection connection=(HttpURLConnection)new URL(base.replaceAll("/+$","")+path).openConnection();
        connection.setRequestMethod("GET");connection.setConnectTimeout(5000);connection.setReadTimeout(10000);
        int status=connection.getResponseCode();
        InputStream stream=status<400?connection.getInputStream():connection.getErrorStream();
        JsonNode result;
        try(InputStream in=stream){result=mapper.readTree(in);}
        assertEquals("HTTP " + status + ": " + result,200,status);
        return result;
    }
}
