package cloud.football.domain.health;

import org.junit.Test;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

public class InjuryRiskRulesTest {
    private static InjuryRiskRules.Sample sample(String id, int gameweek, int minutes) {
        return new InjuryRiskRules.Sample(id, gameweek, minutes);
    }
    /** One 90-minute start per round for eight rounds; rounds are supplied oldest first on purpose. */
    private static List<InjuryRiskRules.Sample> steady() {
        List<InjuryRiskRules.Sample> list = new ArrayList<InjuryRiskRules.Sample>();
        for (int round = 1; round <= 8; round++) list.add(sample("M" + round, round, 90));
        return list;
    }

    @Test public void emptyHistoryIsUnknownAndNotReliable() {
        InjuryRiskRules.Risk risk = InjuryRiskRules.evaluate(new ArrayList<InjuryRiskRules.Sample>(), "FW");
        assertNull(risk.score);
        assertEquals(InjuryRiskRules.LEVEL_UNKNOWN, risk.level);
        assertFalse(risk.reliable);
        assertEquals("FWD", risk.position);
        assertNull(risk.anchorGameweek);
        assertEquals(0, risk.consecutiveAppearances);
    }

    @Test public void steadyFullMatchStarterIsMediumNotHigh() {
        InjuryRiskRules.Risk risk = InjuryRiskRules.evaluate(steady(), "MID");
        assertEquals(0, risk.loadRatio.compareTo(new BigDecimal("1.0")));
        assertTrue(risk.score >= InjuryRiskRules.MEDIUM_THRESHOLD);
        assertTrue(risk.score < InjuryRiskRules.HIGH_THRESHOLD);
        assertEquals(InjuryRiskRules.LEVEL_MEDIUM, risk.level);
        assertTrue(risk.reliable);
        assertEquals(Integer.valueOf(8), risk.anchorGameweek);
        assertEquals("M8", risk.anchorMatchId);
        assertEquals(2, risk.acuteMatches);
        assertEquals(180, risk.acuteMinutes.intValue());
        assertEquals(0, risk.chronicPerMatch.compareTo(new BigDecimal("90.0")));
    }

    @Test public void loadSpikeAgainstOwnBaselineIsHighRisk() {
        List<InjuryRiskRules.Sample> list = new ArrayList<InjuryRiskRules.Sample>();
        list.add(sample("A", 8, 90));
        list.add(sample("B", 7, 90));
        for (int round = 2; round <= 6; round++) list.add(sample("O" + round, round, 45));
        InjuryRiskRules.Risk risk = InjuryRiskRules.evaluate(list, "FWD");
        assertTrue(risk.loadRatio.doubleValue() > 1.3);
        assertTrue(risk.score >= InjuryRiskRules.HIGH_THRESHOLD);
        assertEquals(InjuryRiskRules.LEVEL_HIGH, risk.level);
        assertTrue(risk.loadComparable);
        assertTrue(risk.acuteMinutes.intValue() > risk.chronicPerMatch.intValue());
    }

    @Test public void shortSampleIsFlaggedAsReferenceOnly() {
        List<InjuryRiskRules.Sample> list = new ArrayList<InjuryRiskRules.Sample>();
        list.add(sample("A", 8, 20));
        list.add(sample("B", 7, 15));
        InjuryRiskRules.Risk risk = InjuryRiskRules.evaluate(list, "GK");
        assertFalse(risk.reliable);
        assertEquals("GK", risk.position);
        assertTrue(risk.totalMinutes < InjuryRiskRules.MIN_RELIABLE_MINUTES);
        assertEquals(3, risk.factors.size());
    }

    /** Exactly three factors, nominal weights 50/35/15, and no age input anywhere in the model. */
    @Test public void threeFactorsCoverTheWholeScore() {
        InjuryRiskRules.Risk risk = InjuryRiskRules.evaluate(steady(), "MID");
        assertEquals(3, risk.factors.size());
        double total = 0.0;
        for (InjuryRiskRules.Factor factor : risk.factors) {
            assertFalse("age must not be a factor", "age".equals(factor.code));
            total += factor.weight.doubleValue();
        }
        assertEquals(1.0, total, 0.0001);
    }

    @Test public void sparseMinutesAreNotFlaggedAsLoadSpike() {
        List<InjuryRiskRules.Sample> list = new ArrayList<InjuryRiskRules.Sample>();
        for (int round = 1; round <= 6; round++) list.add(sample("S" + round, round, 25));
        InjuryRiskRules.Risk risk = InjuryRiskRules.evaluate(list, "MID");
        assertFalse(risk.loadComparable);
        assertTrue(risk.score < 35);
        assertEquals(InjuryRiskRules.LEVEL_LOW, risk.level);
    }

    @Test public void windowOrderFollowsRoundNotInputOrder() {
        List<InjuryRiskRules.Sample> shuffled = new ArrayList<InjuryRiskRules.Sample>();
        shuffled.add(sample("M3", 3, 90));
        shuffled.add(sample("M8", 8, 30));
        shuffled.add(sample("M5", 5, 60));
        InjuryRiskRules.Risk risk = InjuryRiskRules.evaluate(shuffled, "DEF");
        assertEquals(Integer.valueOf(8), risk.anchorGameweek);
        assertEquals("M8", risk.anchorMatchId);
        assertEquals(90, risk.acuteMinutes.intValue());
        assertEquals(2, risk.acuteMatches);
    }

    /** Eight straight 90-minute matches means no rest at all, so the consecutive factor must saturate. */
    @Test public void consecutiveAppearancesSaturateWithoutRest() {
        InjuryRiskRules.Risk risk = InjuryRiskRules.evaluate(steady(), "MID");
        assertEquals(8, risk.consecutiveAppearances);
        for (InjuryRiskRules.Factor factor : risk.factors) {
            if ("consecutiveAppearances".equals(factor.code)) {
                assertEquals(0, factor.value.compareTo(BigDecimal.ONE));
            }
        }
    }

    /** One short cameo breaks the run and drops the factor to zero. */
    @Test public void aShortCameoBreaksTheConsecutiveRun() {
        List<InjuryRiskRules.Sample> list = new ArrayList<InjuryRiskRules.Sample>();
        list.add(sample("M8", 8, 90));
        list.add(sample("M7", 7, 20));
        for (int round = 1; round <= 6; round++) list.add(sample("M" + round, round, 90));
        InjuryRiskRules.Risk risk = InjuryRiskRules.evaluate(list, "MID");
        assertEquals(1, risk.consecutiveAppearances);
        for (InjuryRiskRules.Factor factor : risk.factors) {
            if ("consecutiveAppearances".equals(factor.code)) {
                assertEquals(0, factor.value.compareTo(BigDecimal.ZERO));
            }
        }
    }

    @Test public void positionGroupsCoverRawCodes() {
        assertEquals("GK", InjuryRiskRules.positionGroup("GKP"));
        assertEquals("DEF", InjuryRiskRules.positionGroup("CB"));
        assertEquals("MID", InjuryRiskRules.positionGroup("CM"));
        assertEquals("FWD", InjuryRiskRules.positionGroup("ST"));
        assertEquals("UNKNOWN", InjuryRiskRules.positionGroup(null));
    }
}
