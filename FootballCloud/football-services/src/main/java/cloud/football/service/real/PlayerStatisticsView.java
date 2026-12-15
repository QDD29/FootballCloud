package cloud.football.service.real;

import cloud.football.persistence.real.RealMatch;
import cloud.football.persistence.real.RealPlayerMatch;
import cloud.football.service.support.Json;
import cloud.football.domain.DomainException;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.*;

/** Read model: attach canonical fixture context without inferring uncertain club membership. */
public final class PlayerStatisticsView {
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
        if (!fixture.finished && fixture.rawJson != null && fixture.rawJson.contains("finished_provisional")) {
            row.put("provisional", RealMatchView.rawFields(fixture.rawJson).path("finished_provisional").asBoolean(false));
        }
        boolean home = Objects.equals(stat.matchTeamId, fixture.homeTeamId);
        boolean away = Objects.equals(stat.matchTeamId, fixture.awayTeamId);
        row.put("opponentTeamId", home ? fixture.awayTeamId : away ? fixture.homeTeamId : null);
        row.put("venue", home ? "HOME" : away ? "AWAY" : null);
    }

    public static Map<String, Object> totals(List<RealPlayerMatch> rows) {
        int appearances = 0, minutes = 0, goals = 0, assists = 0;
        int minutesRows = 0, goalRows = 0, assistRows = 0;
        for (RealPlayerMatch row : rows) {
            if (row.minutes != null) { minutes += row.minutes; minutesRows++; if (row.minutes > 0) appearances++; }
            if (row.goals != null) { goals += row.goals; goalRows++; }
            if (row.fplAssists != null) { assists += row.fplAssists; assistRows++; }
        }
        Map<String,Object> result=Json.map("appearancesMinutesPositive", minutesRows == 0 ? null : appearances,
            "minutes", minutesRows == 0 ? null : minutes, "goals", goalRows == 0 ? null : goals,
            "fplAssists", assistRows == 0 ? null : assists, "observedRows", rows.size(),
            "minutesKnownRows", minutesRows, "goalsKnownRows", goalRows, "assistsKnownRows", assistRows,
            "definitionVersion", "real-pl-definitions-v1","sourceDefinition","FPL_R2");
        String[] fields={"starts","ownGoals","yellowCards","redCards","saves","fplCleanSheets"};
        for(String field:fields) {
            int total=0,known=0;
            for(RealPlayerMatch row:rows) {Integer value=field(row,field);if(value!=null){total+=value;known++;}}
            result.put(field,known==0?null:total);result.put(field+"KnownRows",known);
        }
        String[][] extras={{"expectedGoals","expected_goals"},{"expectedAssists","expected_assists"},
            {"expectedGoalInvolvements","expected_goal_involvements"},{"expectedGoalsConceded","expected_goals_conceded"},
            {"goalsConceded","goals_conceded"},{"penaltiesSaved","penalties_saved"},{"penaltiesMissed","penalties_missed"},
            {"bonus","bonus"},{"totalPoints","total_points"},{"bps","bps"},
            {"clearancesBlocksInterceptions","clearances_blocks_interceptions"},{"recoveries","recoveries"},
            {"tackles","tackles"},{"defensiveContribution","defensive_contribution"}};
        Map<String,BigDecimal> sums=new LinkedHashMap<>();Map<String,Integer> known=new HashMap<>();
        for(RealPlayerMatch row:rows) {
            if(row.rawJson==null)continue;
            JsonNode raw;
            try{raw=Json.MAPPER.readTree(row.rawJson);}catch(Exception ex){throw new DomainException("DATASET_INVALID","球员来源记录无法解析");}
            for(String[] extra:extras) {
                String text=raw.path(extra[1]).asText("").trim();if(text.isEmpty())continue;
                try{sums.put(extra[0],sums.getOrDefault(extra[0],BigDecimal.ZERO).add(new BigDecimal(text)));}
                catch(NumberFormatException ex){throw new DomainException("DATASET_INVALID","球员统计数值无效: "+extra[1]);}
                known.put(extra[0],known.getOrDefault(extra[0],0)+1);
            }
        }
        for(String[] extra:extras){result.put(extra[0],sums.get(extra[0]));result.put(extra[0]+"KnownRows",known.getOrDefault(extra[0],0));}
        return result;
    }
    private static Integer field(RealPlayerMatch row,String field) {
        switch(field){case "starts":return row.starts;case "ownGoals":return row.ownGoals;
            case "yellowCards":return row.yellowCards;case "redCards":return row.redCards;case "saves":return row.saves;
            case "fplCleanSheets":return row.fplCleanSheets;default:throw new IllegalArgumentException(field);}
    }
    public static Map<String,Map<String,Object>> groupedTotals(List<Object[]> rows) {
        Map<String,Map<String,Object>> result=new HashMap<>();
        String[] fields={"minutes","goals","fplAssists","starts","yellowCards","redCards","saves","fplCleanSheets","appearancesMinutesPositive"};
        for(Object[] row:rows) {
            Map<String,Object> metrics=new LinkedHashMap<>();
            for(int i=0;i<fields.length;i++)metrics.put(fields[i],i==8&&((Number)row[10]).longValue()==0?null:row[i+1]);
            metrics.put("sourceDefinition","FPL_R2");result.put((String)row[0],metrics);
        }
        return result;
    }
}
