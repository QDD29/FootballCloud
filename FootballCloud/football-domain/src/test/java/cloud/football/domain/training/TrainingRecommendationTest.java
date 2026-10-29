package cloud.football.domain.training;

import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
import static cloud.football.domain.training.TrainingRecommendation.*;

public class TrainingRecommendationTest {
    private static MatchSample game(String id, String day, boolean finished, boolean reliable, int minutes,
                                    Integer goals, Integer assists, Integer clean, Integer saves) {
        return new MatchSample(id, day, finished, reliable, minutes, goals, assists, clean, saves);
    }
    private static Set<String> positions(String... values) { return new HashSet<String>(Arrays.asList(values)); }
    private static MatchSample zero(String id, String day) { return game(id, day, true, true, 90, 0, 0, 0, 1); }
    @Test public void mostRecentFiveAndOnlyReliableAppearancesAreUsed() {
        List<MatchSample> games = new ArrayList<MatchSample>();
        for (int i=1; i<=6; i++) games.add(zero("m"+i, "2026-10-0"+i+"T12:00:00Z"));
        games.add(game("bad1", "2026-10-08T12:00:00Z", false, true, 90, 3, 3, 3, 3));
        games.add(game("bad2", "2026-10-09T12:00:00Z", true, false, 90, 3, 3, 3, 3));
        games.add(game("bad3", "2026-10-10T12:00:00Z", true, true, 0, 3, 3, 3, 3));
        games.add(game("bad4", "invalid", true, true, 90, 3, 3, 3, 3));
        List<Recommendation> result = recommend(positions("ST"), games);
        assertEquals(2, result.size());
        assertEquals(TrainingRules.Direction.SHOOTING, result.get(0).direction);
        assertEquals(5, result.get(0).knownCount);
        assertEquals(0, result.get(0).total);
    }
    @Test public void positionsCanProduceSeveralStableRecommendations() {
        List<MatchSample> games = Arrays.asList(zero("1","2026-10-01T12:00:00Z"), zero("2","2026-10-02T12:00:00Z"), zero("3","2026-10-03T12:00:00Z"));
        List<Recommendation> result = recommend(positions("CAM", "CB", "GK"), games);
        assertEquals(4, result.size());
        assertEquals(TrainingRules.Direction.SHOOTING, result.get(0).direction);
        assertEquals(TrainingRules.Direction.PASSING, result.get(1).direction);
        assertEquals(TrainingRules.Direction.DEFENDING, result.get(2).direction);
        assertEquals(TrainingRules.Direction.GOALKEEPING, result.get(3).direction);
        assertEquals(3, result.get(3).total);
    }
    @Test public void attackingPlayersCanReceivePassingRecommendation() {
        List<MatchSample> games=Arrays.asList(zero("1","2026-10-01T12:00:00Z"),zero("2","2026-10-02T12:00:00Z"),zero("3","2026-10-03T12:00:00Z"));
        List<Recommendation> result=recommend(positions("ST"),games);
        assertEquals(TrainingRules.Direction.SHOOTING,result.get(0).direction);
        assertEquals(TrainingRules.Direction.PASSING,result.get(1).direction);
    }
    @Test public void nullMetricsDoNotCountAsZero() {
        List<MatchSample> games = Arrays.asList(
            game("1","2026-10-01T12:00:00Z",true,true,90,0,0,0,0),
            game("2","2026-10-02T12:00:00Z",true,true,90,0,0,0,0),
            game("3","2026-10-03T12:00:00Z",true,true,90,null,null,null,null));
        assertTrue(recommend(positions("ST", "CM", "CB", "GK"), games).isEmpty());
    }
    @Test public void knownPositiveGoalsPreventShootingRecommendation() {
        List<MatchSample> games = Arrays.asList(zero("1","2026-10-01T12:00:00Z"),zero("2","2026-10-02T12:00:00Z"),game("3","2026-10-03T12:00:00Z",true,true,90,1,0,0,0));
        for (Recommendation item : recommend(positions("ST"), games)) assertNotEquals(TrainingRules.Direction.SHOOTING, item.direction);
    }
    @Test public void tiedKickoffsUseMatchIdToSelectFive() {
        List<MatchSample> games = new ArrayList<MatchSample>();
        for (int i = 6; i >= 1; i--) games.add(game("m"+i, "2026-10-01T12:00:00Z", true, true, 90, i == 6 ? 1 : 0, null, null, null));
        List<Recommendation> result = recommend(positions("ST"), games);
        assertEquals(1, result.size());
        assertEquals(5, result.get(0).knownCount);
    }
    @Test public void recentEvidenceContainsExactlyTheSameFiveReliableAppearances() {
        List<MatchSample> games = new ArrayList<MatchSample>();
        for (int i=1; i<=6; i++) games.add(zero("m"+i, "2026-10-0"+i+"T12:00:00Z"));
        games.add(game("invalid", "2026-10-07T12:00:00Z", true, false, 90, 0, 0, 0, 0));
        List<MatchSample> recent = recentMatches(games);
        assertEquals(5, recent.size());
        assertEquals("m6", recent.get(0).id);
        assertEquals("m2", recent.get(4).id);
    }

}
