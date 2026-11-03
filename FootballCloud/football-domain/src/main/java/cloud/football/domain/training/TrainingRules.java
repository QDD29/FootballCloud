package cloud.football.domain.training;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Pure, versioned training rules. No original published ability is modified. */
public final class TrainingRules {
    public enum Direction { SHOOTING, PASSING, FITNESS, DEFENDING, GOALKEEPING }
    public enum Tier { SHORT, MEDIUM, LONG }
    private static final BigDecimal CAP = new BigDecimal("100");
    private TrainingRules() { }

    public static List<String> codes(Direction direction) {
        if (direction == null) throw new IllegalArgumentException("Direction required");
        switch (direction) {
            case SHOOTING: return immutable("finishing", "shotpower", "longshots");
            case PASSING: return immutable("shortpassing", "longpassing", "vision");
            case FITNESS: return immutable("stamina", "acceleration", "sprintspeed");
            case DEFENDING: return immutable("defensiveawareness", "interceptions", "standingtackle");
            case GOALKEEPING: return immutable("gkdiving", "gkhandling", "gkreflexes");
            default: throw new IllegalArgumentException("Unknown direction");
        }
    }
    private static List<String> immutable(String... values) { return Collections.unmodifiableList(Arrays.asList(values)); }
    public static int hours(Tier tier) {
        if (tier == null) throw new IllegalArgumentException("Tier required");
        switch (tier) {
            case SHORT: return 24;
            case MEDIUM: return 72;
            case LONG: return 168;
            default: throw new IllegalArgumentException("Unknown tier");
        }
    }
    public static BigDecimal requestedGain(Tier tier) {
        if (tier == null) throw new IllegalArgumentException("Tier required");
        switch (tier) {
            case SHORT: return BigDecimal.ONE;
            case MEDIUM: return new BigDecimal("2");
            case LONG: return new BigDecimal("3");
            default: throw new IllegalArgumentException("Unknown tier");
        }
    }
    public static Change preview(BigDecimal base, BigDecimal existingBonus, Tier tier) {
        BigDecimal gain = requestedGain(tier);
        BigDecimal bonus = existingBonus == null ? BigDecimal.ZERO : existingBonus;
        if (bonus.signum() < 0 || bonus.compareTo(CAP) > 0) throw new IllegalArgumentException("Invalid bonus");
        boolean known = base != null && base.signum() >= 0 && base.compareTo(CAP) <= 0;
        BigDecimal current = known ? base.add(bonus).min(CAP) : null;
        BigDecimal available = known ? CAP.subtract(current) : CAP.subtract(bonus);
        BigDecimal actual = gain.min(available);
        return new Change(known, current, actual, known ? current.add(actual) : null, bonus.add(actual));
    }
    public static final class Change {
        public final boolean baselineKnown;
        public final BigDecimal currentValue, plannedGain, expectedValue, bonusAfter;
        private Change(boolean baselineKnown, BigDecimal currentValue, BigDecimal plannedGain, BigDecimal expectedValue, BigDecimal bonusAfter) {
            this.baselineKnown = baselineKnown;
            this.currentValue = currentValue;
            this.plannedGain = plannedGain;
            this.expectedValue = expectedValue;
            this.bonusAfter = bonusAfter;
        }
    }
}
