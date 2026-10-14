package cloud.football.service.real;

import cloud.football.persistence.real.RealMatch;
import cloud.football.persistence.real.RealPlayerMatch;
import cloud.football.service.support.Json;
import java.util.*;

/** Read model: attach canonical fixture context without inferring uncertain club membership. */
final class PlayerStatisticsView {
    private PlayerStatisticsView() { }

    static Map<String, RealMatch> fixtures(List<RealMatch> fixtures) {
        Map<String, RealMatch> index = new HashMap<>();
        for (RealMatch fixture : fixtures) index.put(fixture.publicId, fixture);
        return index;
    }

    static void attachFixture(Map<String, Object> row, RealPlayerMatch stat, RealMatch fixture) {
        if (fixture == null) return;
        row.put("kickoffUtc", fixture.kickoffUtc);
        row.put("gameweek", fixture.gameweek);
        row.put("homeTeamId", fixture.homeTeamId);
        row.put("awayTeamId", fixture.awayTeamId);
        row.put("homeGoals", fixture.homeGoals);
        row.put("awayGoals", fixture.awayGoals);
        row.put("finished", fixture.finished);
        boolean home = Objects.equals(stat.matchTeamId, fixture.homeTeamId);
        boolean away = Objects.equals(stat.matchTeamId, fixture.awayTeamId);
        row.put("opponentTeamId", home ? fixture.awayTeamId : away ? fixture.homeTeamId : null);
        row.put("venue", home ? "HOME" : away ? "AWAY" : null);
    }

    static Map<String, Object> totals(List<RealPlayerMatch> rows) {
        int appearances = 0, minutes = 0, goals = 0, assists = 0;
        int minutesRows = 0, goalRows = 0, assistRows = 0;
        for (RealPlayerMatch row : rows) {
            if (row.minutes != null) { minutes += row.minutes; minutesRows++; if (row.minutes > 0) appearances++; }
            if (row.goals != null) { goals += row.goals; goalRows++; }
            if (row.fplAssists != null) { assists += row.fplAssists; assistRows++; }
        }
        return Json.map("appearancesMinutesPositive", minutesRows == 0 ? null : appearances,
            "minutes", minutesRows == 0 ? null : minutes, "goals", goalRows == 0 ? null : goals,
            "fplAssists", assistRows == 0 ? null : assists, "observedRows", rows.size(),
            "minutesKnownRows", minutesRows, "goalsKnownRows", goalRows, "assistsKnownRows", assistRows,
            "definitionVersion", "real-pl-definitions-v1");
    }
}
