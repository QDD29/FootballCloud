package cloud.football.service.real;

import cloud.football.domain.DomainException;
import cloud.football.domain.real.StandingsCalculator;
import cloud.football.persistence.real.*;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.*;
import java.util.*;

/** Season overview computed from published fixtures and PL team observations, without mixing FPL fields. */
public final class TeamStatisticsView {
    private TeamStatisticsView() { }
    public static Map<String,Object> overview(String teamId,List<RealMatch> matches,List<RealTeamMatch> rows) {
        List<StandingsCalculator.MatchResult> fixtures=new ArrayList<>();
        for(RealMatch match:matches)fixtures.add(new StandingsCalculator.MatchResult(match.publicId,match.homeTeamId,
            match.awayTeamId,match.homeGoals,match.awayGoals,match.finished));
        StandingsCalculator.Entry standing=null;
        for(StandingsCalculator.Entry entry:new StandingsCalculator().calculate(fixtures))if(teamId.equals(entry.teamId))standing=entry;
        String[] codes={"possessionPercentage","totalScoringAtt","ontargetScoringAtt","totalPass","accuratePass",
            "totalTackle","expectedGoals","expectedAssists","totalYelCard","totalRedCard","saves","wonCorners",
            "bigChanceCreated","bigChanceMissed","totalClearance","interception","duelWon","duelLost"};
        Map<String,BigDecimal> sums=new LinkedHashMap<>();Map<String,Integer> known=new HashMap<>();
        for(RealTeamMatch row:rows) {
            JsonNode raw;
            try{raw=Json.MAPPER.readTree(row.rawJson);}catch(Exception ex){throw new DomainException("DATASET_INVALID","球队来源记录无法解析");}
            for(String code:codes) {
                String text=raw.path(code).asText("").trim();if(text.isEmpty())continue;
                try{sums.put(code,sums.getOrDefault(code,BigDecimal.ZERO).add(new BigDecimal(text)));}
                catch(NumberFormatException ex){throw new DomainException("DATASET_INVALID","球队统计数值无效: "+code);}
                known.put(code,known.getOrDefault(code,0)+1);
            }
        }
        Map<String,Object> metrics=new LinkedHashMap<>();
        for(String code:codes) {
            int count=known.getOrDefault(code,0);BigDecimal value=sums.get(code);boolean average="possessionPercentage".equals(code);
            if(value!=null&&average)value=value.divide(BigDecimal.valueOf(count),2,RoundingMode.HALF_UP);
            metrics.put(code,Json.map("value",value,"aggregation",average?"AVERAGE":"SUM","knownRows",count,
                "totalRows",rows.size(),"quality",count==0?"UNKNOWN":count<rows.size()?"PARTIAL":"AVAILABLE","sourceDefinition","PL_R3"));
        }
        return Json.map("availability",standing==null&&rows.isEmpty()?"NOT_PROVIDED":"AVAILABLE",
            "standings",standing,"standingsSourceDefinition","R1_FIXTURE_RESULTS","teamMetrics",metrics,
            "definitionVersion","real-pl-definitions-v1");
    }
}
