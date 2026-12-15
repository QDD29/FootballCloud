package cloud.football.service.real;

import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.*;
import javax.ejb.*;

/** Read only the event metadata from the Premier League match feed. */
@Singleton @LocalBean @Lock(LockType.READ)
@TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
public class MatchTimeline {
    private static final String BASE = "https://sdp-prem-prod.premier-league-prod.pulselive.com/api/v2/matches/";
    private static final Set<String> TYPES = new HashSet<>(Arrays.asList(
        "start","end 1","end 2","end 14","goal","own goal","penalty goal","penalty saved",
        "penalty missed","penalty won","yellow card","second yellow card","red card",
        "substitution","contentious referee decisions","added time"));
    private final Map<String,Entry> recent = Collections.synchronizedMap(new LinkedHashMap<String,Entry>(64,.75f,true) {
        protected boolean removeEldestEntry(Map.Entry<String,Entry> e) { return size()>128; }
    });
    private static final class Entry {
        final long until;
        final List<Map<String,Object>> events;
        Entry(List<Map<String,Object>> events, long ttl) {
            this.events = events;
            until = System.currentTimeMillis() + ttl;
        }
    }

    public List<Map<String,Object>> load(String code, boolean finished) {
        if (!code.matches("[0-9]{1,10}")) return Collections.emptyList();
        Entry hit = recent.get(code);
        if (hit != null && hit.until > System.currentTimeMillis()) return hit.events;
        List<Map<String,Object>> events = new ArrayList<>();
        String cursor = "";
        try {
            for (int page=0; page<6; page++) {
                JsonNode data = fetch(code, cursor);
                if (!data.path("data").isArray()) return null;
                for (JsonNode row : data.path("data")) {
                    Map<String,Object> event = extract(row);
                    if (event != null) events.add(event);
                }
                String next = data.path("pagination").path("_next").asText("");
                if (next.isEmpty()) {
                    if (!events.isEmpty()) recent.put(code, new Entry(events, finished ? 21600000L : 300000L));
                    return events;
                }
                if (next.equals(cursor) || next.length()>2048) return null;
                cursor = next;
            }
        } catch (IOException ex) {
            if (hit != null && finished) return hit.events;
        }
        return null;
    }

    static Map<String,Object> extract(JsonNode row) {
        String type = row.path("type").asText("");
        if (!TYPES.contains(type)) return null;
        String minute = row.path("time").asText("").trim().replace("'","");
        if (!minute.matches("[0-9]{1,3}(\\+[0-9]{1,2})?")) minute = "";
        String team = identifier(row,"team1","TEAM");
        String player = identifier(row,"player1","PLAYER");
        String other = identifier(row,"player2","PLAYER");
        if (type.equals("start") || type.startsWith("end ") || type.equals("added time")) team = null;
        return Json.map("type",type, "minute",minute, "teamId",team, "playerId",player, "otherPlayerId",other);
    }

    private static String identifier(JsonNode row, String key, String kind) {
        String id = row.path(key).asText("");
        return id.matches("[0-9]{1,12}") ? "REAL:PL:"+kind+":"+id : null;
    }

    private JsonNode fetch(String code, String cursor) throws IOException {
        String query = "?lang=en&_limit=100" + (cursor.isEmpty() ? "" : "&_next="+URLEncoder.encode(cursor,"UTF-8"));
        HttpURLConnection connection = (HttpURLConnection)new URL(BASE+code+"/commentary"+query).openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(3500);
        connection.setReadTimeout(5000);
        connection.setRequestProperty("Accept","application/json");
        connection.setRequestProperty("User-Agent","FootballCloud-Academic/1.0");
        try {
            if (connection.getResponseCode()!=200) throw new IOException("Match commentary unavailable");
            try (InputStream in = connection.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                int n;
                while ((n=in.read(buffer))!=-1) {
                    if (out.size()+n > 1024*1024) throw new IOException("Match commentary too large");
                    out.write(buffer,0,n);
                }
                JsonNode result = Json.MAPPER.readTree(out.toByteArray());
                if (result==null) throw new IOException("Empty match response");
                return result;
            }
        } finally { connection.disconnect(); }
    }
}
