// 用途：按近期负荷、连续出场和位置计算风险。
package cloud.football.domain.health;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Pure, versioned workload-risk rules for player availability hints.
 * Everything is counted in matches: the window is the player's most recent N matches, never a calendar span,
 * so nothing depends on a season clock, a "today", or day-by-day progress.
 * Output is a workload hint only: it is never a medical diagnosis, and unknown inputs are left unknown.
 */
public final class InjuryRiskRules {
    public static final String VERSION = "INJURY_RISK_V3";
    public static final String LEVEL_LOW = "LOW";
    public static final String LEVEL_MEDIUM = "MEDIUM";
    public static final String LEVEL_HIGH = "HIGH";
    public static final String LEVEL_UNKNOWN = "UNKNOWN";
    /** Below this many recorded minutes the score is flagged as reference-only. */
    public static final int MIN_RELIABLE_MINUTES = 450;
    public static final int MIN_RELIABLE_APPEARANCES = 6;
    /** Below this per-match chronic load the load ratio is too noisy to score. */
    public static final int MIN_COMPARABLE_CHRONIC_PER_MATCH = 35;
    public static final int HIGH_THRESHOLD = 56;
    public static final int MEDIUM_THRESHOLD = 28;
    public static final int ACUTE_MATCHES = 2;
    public static final int CHRONIC_MATCHES = 8;
    /** A "real appearance" for the consecutive-run factor; shorter cameos do not count as a full outing. */
    public static final int APPEARANCE_MINUTES = 45;
    /** Three straight appearances is normal rotation; eight straight means no rest at all. */
    public static final int CONSECUTIVE_FLOOR = 3;
    public static final int CONSECUTIVE_FULL = 8;
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final double W_LOAD = 0.50, W_VOLUME = 0.35, W_CONSECUTIVE = 0.15;
    private static final double LOAD_RATIO_FLOOR = 1.0, LOAD_RATIO_SPAN = 0.30;
    private static final double VOLUME_FLOOR_MINUTES = 55, VOLUME_SPAN_MINUTES = 30;

    private InjuryRiskRules() { }

    /** One match as seen by the rules: no timestamps, only the match identity, its round and the minutes played. */
    public static final class Sample {
        public final String matchId;
        public final Integer gameweek;
        public final int minutes;
        public Sample(String matchId, Integer gameweek, int minutes) {
            if (minutes < 0) throw new IllegalArgumentException("minutes must not be negative");
            this.matchId = matchId;
            this.gameweek = gameweek;
            this.minutes = minutes;
        }
    }

    public static final class Factor {
        public final String code;
        public final String label;
        public final BigDecimal weight;
        /** Normalised 0..1 contribution before weighting. */
        public final BigDecimal value;
        private Factor(String code, String label, double weight, double value) {
            this.code = code;
            this.label = label;
            this.weight = BigDecimal.valueOf(weight).setScale(3, RoundingMode.HALF_UP);
            this.value = BigDecimal.valueOf(value).setScale(3, RoundingMode.HALF_UP);
        }
        public String describe() {
            return label + "占 " + weight.movePointRight(2).setScale(0, RoundingMode.HALF_UP) + "%，当前水平 " + value;
        }
    }

    public static final class Risk {
        public final Integer score;
        public final String level;
        public final boolean reliable;
        public final BigDecimal acuteMinutes;
        public final int acuteMatches;
        public final BigDecimal chronicMinutes;
        public final BigDecimal chronicPerMatch;
        public final BigDecimal loadRatio;
        public final int consecutiveAppearances;
        public final int appearances;
        public final int totalMinutes;
        public final Integer anchorGameweek;
        public final String anchorMatchId;
        public final String position;
        public final boolean loadComparable;
        public final List<Factor> factors;
        private Risk(Integer score, String level, boolean reliable, BigDecimal acuteMinutes, int acuteMatches,
                     BigDecimal chronicMinutes, BigDecimal chronicPerMatch, BigDecimal loadRatio,
                     int consecutiveAppearances, int appearances, int totalMinutes, Integer anchorGameweek,
                     String anchorMatchId, String position, boolean loadComparable, List<Factor> factors) {
            this.score = score;
            this.level = level;
            this.reliable = reliable;
            this.acuteMinutes = acuteMinutes;
            this.acuteMatches = acuteMatches;
            this.chronicMinutes = chronicMinutes;
            this.chronicPerMatch = chronicPerMatch;
            this.loadRatio = loadRatio;
            this.consecutiveAppearances = consecutiveAppearances;
            this.appearances = appearances;
            this.totalMinutes = totalMinutes;
            this.anchorGameweek = anchorGameweek;
            this.anchorMatchId = anchorMatchId;
            this.position = position;
            this.loadComparable = loadComparable;
            this.factors = Collections.unmodifiableList(factors);
        }
    }

    /**
     * Samples must arrive newest match first; when a round is present the list is re-ordered by round descending so a
     * caller cannot accidentally score an older match as the anchor. "Consecutive appearances" counts, from the newest
     * match backwards, how many matches in a row the player completed at least {@link #APPEARANCE_MINUTES} minutes.
     */
    public static Risk evaluate(List<Sample> samples, String position) {
        List<Sample> ordered = new ArrayList<Sample>(samples == null ? Collections.<Sample>emptyList() : samples);
        Collections.sort(ordered, new Comparator<Sample>() {
            @Override public int compare(Sample a, Sample b) {
                if (a.gameweek != null && b.gameweek != null && !a.gameweek.equals(b.gameweek)) {
                    return b.gameweek.compareTo(a.gameweek);
                }
                return 0;
            }
        });
        String group = positionGroup(position);
        if (ordered.isEmpty()) {
            return new Risk(null, LEVEL_UNKNOWN, false, null, 0, null, null, null, 0, 0, 0, null, null, group,
                    false, Collections.<Factor>emptyList());
        }
        int window = Math.min(ordered.size(), CHRONIC_MATCHES);
        long acuteMinutes = 0L, chronicMinutes = 0L;
        int acuteCount = 0, appearances = 0, totalMinutes = 0, streak = 0;
        boolean streakOpen = true;
        for (int i = 0; i < ordered.size(); i++) {
            Sample s = ordered.get(i);
            totalMinutes += s.minutes;
            if (s.minutes > 0) appearances++;
            if (i < window && streakOpen && s.minutes >= APPEARANCE_MINUTES) streak++;
            else streakOpen = false;
            if (i < ACUTE_MATCHES) { acuteMinutes += s.minutes; acuteCount++; }
            if (i < window) chronicMinutes += s.minutes;
        }
        Sample anchor = ordered.get(0);
        BigDecimal acute = BigDecimal.valueOf(acuteMinutes);
        BigDecimal chronic = BigDecimal.valueOf(chronicMinutes);
        BigDecimal chronicPerMatch = window == 0 ? null
                : chronic.divide(BigDecimal.valueOf(window), 3, RoundingMode.HALF_UP);
        BigDecimal acutePerMatch = acuteCount == 0 ? null
                : acute.divide(BigDecimal.valueOf(acuteCount), 3, RoundingMode.HALF_UP);
        BigDecimal ratio = chronicPerMatch == null || chronicPerMatch.signum() == 0 || acutePerMatch == null ? null
                : acutePerMatch.divide(chronicPerMatch, 3, RoundingMode.HALF_UP);

        boolean loadComparable = chronicPerMatch != null
                && chronicPerMatch.compareTo(BigDecimal.valueOf(MIN_COMPARABLE_CHRONIC_PER_MATCH)) >= 0;
        double load = !loadComparable || ratio == null ? 0.0
                : clamp01((ratio.doubleValue() - LOAD_RATIO_FLOOR) / LOAD_RATIO_SPAN);
        double volume = chronicPerMatch == null ? 0.0
                : clamp01((chronicPerMatch.doubleValue() - VOLUME_FLOOR_MINUTES) / VOLUME_SPAN_MINUTES);
        double consecutive = clamp01((streak - CONSECUTIVE_FLOOR)
                / (double) (CONSECUTIVE_FULL - CONSECUTIVE_FLOOR));

        double wLoad = W_LOAD, wVolume = W_VOLUME, wConsecutive = W_CONSECUTIVE;
        double multiplier = positionMultiplier(group);
        double raw = multiplier * (wLoad * load + wVolume * volume + wConsecutive * consecutive);
        int score = (int) Math.round(clamp01(raw) * 100);
        String level = score >= HIGH_THRESHOLD ? LEVEL_HIGH : score >= MEDIUM_THRESHOLD ? LEVEL_MEDIUM : LEVEL_LOW;
        boolean reliable = totalMinutes >= MIN_RELIABLE_MINUTES && appearances >= MIN_RELIABLE_APPEARANCES;

        List<Factor> factors = new ArrayList<Factor>();
        factors.add(new Factor("loadSpike", "负荷突增", wLoad, load));
        factors.add(new Factor("matchVolume", "场均负荷", wVolume, volume));
        factors.add(new Factor("consecutiveAppearances", "连续出场", wConsecutive, consecutive));

        return new Risk(score, level, reliable, acute, acuteCount, chronic, chronicPerMatch, ratio, streak,
                appearances, totalMinutes, anchor.gameweek, anchor.matchId, group, loadComparable, factors);
    }

    /** Maps common position codes onto the four risk groups used by the rules. */
    public static String positionGroup(String position) {
        if (position == null) return "UNKNOWN";
        String p = position.trim().toUpperCase(java.util.Locale.ROOT);
        if (p.isEmpty()) return "UNKNOWN";
        if (p.equals("GK") || p.equals("GKP") || p.equals("GOALKEEPER") || p.startsWith("GK")) return "GK";
        if (p.equals("DEF") || p.equals("DF") || p.equals("DEFENDER") || p.startsWith("CB") || p.startsWith("LB")
                || p.startsWith("RB") || p.startsWith("LWB") || p.startsWith("RWB")) return "DEF";
        if (p.equals("MID") || p.equals("MF") || p.equals("MIDFIELDER") || p.startsWith("CM") || p.startsWith("DM")
                || p.startsWith("AM") || p.startsWith("LM") || p.startsWith("RM")) return "MID";
        if (p.equals("FWD") || p.equals("FW") || p.equals("ATT") || p.equals("ST") || p.startsWith("ST")
                || p.startsWith("CF") || p.startsWith("LW") || p.startsWith("RW")) return "FWD";
        return "UNKNOWN";
    }

    public static double positionMultiplier(String group) {
        if ("GK".equals(group)) return 0.85;
        if ("DEF".equals(group)) return 0.95;
        if ("MID".equals(group)) return 1.05;
        if ("FWD".equals(group)) return 1.12;
        return 1.0;
    }

    public static BigDecimal hundred() { return HUNDRED; }

    private static double clamp01(double value) { return value < 0 ? 0 : value > 1 ? 1 : value; }
}
