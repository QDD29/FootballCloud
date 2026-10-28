package cloud.football.domain.training;

import org.junit.Test;
import java.math.BigDecimal;
import java.util.Arrays;
import static org.junit.Assert.*;

public class TrainingRulesTest {
    private static BigDecimal n(String value) { return new BigDecimal(value); }
    private static void equalsNumber(String expected, BigDecimal actual) {
        assertNotNull(actual);
        assertEquals(0, n(expected).compareTo(actual));
    }
    @Test public void directionsAndDurationsHaveStableRules() {
        assertEquals(Arrays.asList("finishing", "shotpower", "longshots"), TrainingRules.codes(TrainingRules.Direction.SHOOTING));
        assertEquals(Arrays.asList("shortpassing", "longpassing", "vision"), TrainingRules.codes(TrainingRules.Direction.PASSING));
        assertEquals(Arrays.asList("stamina", "acceleration", "sprintspeed"), TrainingRules.codes(TrainingRules.Direction.FITNESS));
        assertEquals(Arrays.asList("defensiveawareness", "interceptions", "standingtackle"), TrainingRules.codes(TrainingRules.Direction.DEFENDING));
        assertEquals(Arrays.asList("gkdiving", "gkhandling", "gkreflexes"), TrainingRules.codes(TrainingRules.Direction.GOALKEEPING));
        assertEquals(24, TrainingRules.hours(TrainingRules.Tier.SHORT));
        assertEquals(72, TrainingRules.hours(TrainingRules.Tier.MEDIUM));
        assertEquals(168, TrainingRules.hours(TrainingRules.Tier.LONG));
        equalsNumber("1", TrainingRules.requestedGain(TrainingRules.Tier.SHORT));
        equalsNumber("2", TrainingRules.requestedGain(TrainingRules.Tier.MEDIUM));
        equalsNumber("3", TrainingRules.requestedGain(TrainingRules.Tier.LONG));
    }
    @Test public void knownScoresRespectTheCapAndExistingBonus() {
        TrainingRules.Change c = TrainingRules.preview(n("99.5"), BigDecimal.ZERO, TrainingRules.Tier.LONG);
        assertTrue(c.baselineKnown);
        equalsNumber("99.5", c.currentValue);
        equalsNumber("0.5", c.plannedGain);
        equalsNumber("100", c.expectedValue);
        equalsNumber("0.5", c.bonusAfter);
        c = TrainingRules.preview(n("98"), n("1"), TrainingRules.Tier.LONG);
        equalsNumber("99", c.currentValue);
        equalsNumber("1", c.plannedGain);
        equalsNumber("2", c.bonusAfter);
        equalsNumber("0", TrainingRules.preview(n("100"), BigDecimal.ZERO, TrainingRules.Tier.SHORT).plannedGain);
    }
    @Test public void unknownBaselineNeverInventsAbsoluteValue() {
        for (BigDecimal base : new BigDecimal[] {null, n("-1"), n("100.1")}) {
            TrainingRules.Change c = TrainingRules.preview(base, n("2"), TrainingRules.Tier.SHORT);
            assertFalse(c.baselineKnown);
            assertNull(c.currentValue);
            assertNull(c.expectedValue);
            equalsNumber("1", c.plannedGain);
            equalsNumber("3", c.bonusAfter);
        }
        equalsNumber("100", TrainingRules.preview(null, n("99"), TrainingRules.Tier.LONG).bonusAfter);
    }
    @Test(expected=IllegalArgumentException.class) public void missingDirectionRejected() { TrainingRules.codes(null); }
    @Test(expected=IllegalArgumentException.class) public void missingTierRejected() { TrainingRules.hours(null); }
}
