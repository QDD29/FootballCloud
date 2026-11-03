package cloud.football.service.analytics;

import cloud.football.service.support.Json;
import java.math.*;
import java.util.*;

/** Detached immutable cache payload: never stores JPA entities or mutable JSON trees. */
final class AnalyticsPlayer {
    final String id,name,position,minutesSource;
    final List<String> teamIds,teamNames;
    final BigDecimal minutes;
    final Map<String,Cell> metrics;
    AnalyticsPlayer(String id,String name,String position,Map<String,String> teams,BigDecimal minutes,String minutesSource,Map<String,Cell> metrics) {
        this.id=id;this.name=name;this.position=position;this.minutes=minutes;this.minutesSource=minutesSource;
        this.teamIds=Collections.unmodifiableList(new ArrayList<>(teams.keySet()));this.teamNames=Collections.unmodifiableList(new ArrayList<>(teams.values()));
        this.metrics=Collections.unmodifiableMap(new LinkedHashMap<>(metrics));
    }
    static final class Cell {
        final BigDecimal total,pairedTotal,pairedMinutes;
        final int knownRows,totalRows,pairedRows;
        Cell(BigDecimal total,BigDecimal pairedTotal,BigDecimal pairedMinutes,int known,int all,int paired) {
            this.total=total;this.pairedTotal=pairedTotal;this.pairedMinutes=pairedMinutes;knownRows=known;totalRows=all;pairedRows=paired;
        }
        BigDecimal value(boolean per90) {
            if(!per90)return total;
            return pairedTotal==null||pairedMinutes==null||pairedMinutes.signum()<=0?null:pairedTotal.multiply(BigDecimal.valueOf(90)).divide(pairedMinutes,8,RoundingMode.HALF_UP);
        }
        Map<String,Object> coverage(boolean per90) {
            int known=per90?pairedRows:knownRows;
            return Json.map("knownRows",known,"totalRows",totalRows,"minutes",per90?pairedMinutes:null,
                "quality",known==0?"UNKNOWN":known<totalRows?"PARTIAL":"AVAILABLE");
        }
    }
    static final class Accumulator {
        BigDecimal total,pairedTotal,pairedMinutes;int known,all,paired;
        void add(BigDecimal value,BigDecimal minutes) {
            all++;if(value==null)return;total=total==null?value:total.add(value);known++;
            if(minutes!=null&&minutes.signum()>=0){pairedTotal=pairedTotal==null?value:pairedTotal.add(value);pairedMinutes=pairedMinutes==null?minutes:pairedMinutes.add(minutes);paired++;}
        }
        Cell freeze(){return new Cell(total,pairedTotal,pairedMinutes,known,all,paired);}
    }
}
