package cloud.football.service.real;

import cloud.football.service.support.Json;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;

public class MatchTimelineTest {
    @Test public void keepsAddedTimeAndBothPlayersWithoutRetainingCommentary() {
        Map<String,Object> event = MatchTimeline.extract(Json.MAPPER.valueToTree(Json.map(
            "type","substitution","time","90'+4'","team1","43","player1","12","player2","21","comment","unused")));
        assertEquals("90+4",event.get("minute"));
        assertEquals("REAL:PL:PLAYER:12",event.get("playerId"));
        assertEquals("REAL:PL:PLAYER:21",event.get("otherPlayerId"));
        assertEquals("REAL:PL:TEAM:43",event.get("teamId"));
        assertFalse(event.containsKey("comment"));
    }
    @Test public void excludesIncidentalEventsAndRejectsInvalidIdentifiers() {
        assertNull(MatchTimeline.extract(Json.MAPPER.valueToTree(Json.map("type","corner"))));
        Map<String,Object> goal = MatchTimeline.extract(Json.MAPPER.valueToTree(Json.map(
            "type","own goal","player1","invalid","time"," ")));
        assertEquals("", goal.get("minute"));
        assertNull(goal.get("playerId"));
        assertTrue(new MatchTimeline().load("../",true).isEmpty());
    }
}
