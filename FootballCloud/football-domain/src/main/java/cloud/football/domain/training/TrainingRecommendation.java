package cloud.football.domain.training;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.*;

/** Recommendations use only reliable, completed appearances and known metrics. */
public final class TrainingRecommendation {
    private TrainingRecommendation() { }
    public static final class MatchSample {
        public final String id, kickoff;
        public final boolean finished, reliable;
        public final int minutes;
        public final Integer goals, assists, cleanSheets, saves;
        public MatchSample(String id, String kickoff, boolean finished, boolean reliable, int minutes,
                           Integer goals, Integer assists, Integer cleanSheets, Integer saves) {
            this.id=id; this.kickoff=kickoff; this.finished=finished; this.reliable=reliable; this.minutes=minutes;
            this.goals=goals; this.assists=assists; this.cleanSheets=cleanSheets; this.saves=saves;
        }
    }
    public static final class Recommendation {
        public final TrainingRules.Direction direction;
        public final String reasonCode;
        public final int knownCount, total;
        private Recommendation(TrainingRules.Direction direction, String reasonCode, int knownCount, int total) {
            this.direction=direction; this.reasonCode=reasonCode; this.knownCount=knownCount; this.total=total;
        }
    }
    private static final class Eligible {
        final MatchSample sample; final Instant kickoff;
        Eligible(MatchSample sample, Instant kickoff) { this.sample=sample; this.kickoff=kickoff; }
    }
    public static List<MatchSample> recentMatches(List<MatchSample> samples) {
        List<Eligible> eligible = new ArrayList<Eligible>();
        if (samples != null) for (MatchSample sample : samples) {
            if (sample == null || sample.id == null || sample.kickoff == null || !sample.finished || !sample.reliable || sample.minutes <= 0) continue;
            try { eligible.add(new Eligible(sample, Instant.parse(sample.kickoff))); }
            catch (DateTimeParseException ignored) { }
        }
        Collections.sort(eligible, new Comparator<Eligible>() {
            public int compare(Eligible a, Eligible b) {
                int byTime = b.kickoff.compareTo(a.kickoff);
                return byTime != 0 ? byTime : a.sample.id.compareTo(b.sample.id);
            }
        });
        List<MatchSample> recent = new ArrayList<MatchSample>();
        for (Eligible item : eligible.subList(0, Math.min(5, eligible.size()))) recent.add(item.sample);
        return Collections.unmodifiableList(recent);
    }
    public static List<Recommendation> recommend(Set<String> positions, List<MatchSample> samples) {
        List<MatchSample> recent = recentMatches(samples);
        Set<String> normalized = new HashSet<String>();
        if (positions != null) for (String position : positions) if (position != null) normalized.add(position.trim().toUpperCase(Locale.ROOT));
        List<Recommendation> result = new ArrayList<Recommendation>();
        add(result, recent, normalized, new String[]{"FWD","ST","LW","RW","CAM"}, TrainingRules.Direction.SHOOTING, "ZERO_GOALS", 0, false);
        add(result, recent, normalized, new String[]{"MID","CDM","CM","CAM","LM","RM","FWD","ST","LW","RW"}, TrainingRules.Direction.PASSING, "ZERO_FPL_ASSISTS", 1, false);
        add(result, recent, normalized, new String[]{"DEF","RB","CB","LB","CDM"}, TrainingRules.Direction.DEFENDING, "ZERO_FPL_CLEAN_SHEETS", 2, false);
        add(result, recent, normalized, new String[]{"GK"}, TrainingRules.Direction.GOALKEEPING, "RECORDED_SAVES", 3, true);
        return Collections.unmodifiableList(result);
    }
    private static void add(List<Recommendation> out, List<MatchSample> games, Set<String> positions, String[] eligiblePositions,
                            TrainingRules.Direction direction, String reason, int metric, boolean positive) {
        if (Collections.disjoint(positions, Arrays.asList(eligiblePositions))) return;
        int known=0, total=0;
        for (MatchSample s : games) {
            Integer value = metric == 0 ? s.goals : metric == 1 ? s.assists : metric == 2 ? s.cleanSheets : s.saves;
            if (value != null) { known++; total += value; }
        }
        if (known >= 3 && (positive ? total > 0 : total == 0)) out.add(new Recommendation(direction, reason, known, total));
    }
}
