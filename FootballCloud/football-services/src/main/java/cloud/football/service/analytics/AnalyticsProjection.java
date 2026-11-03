package cloud.football.service.analytics;

import cloud.football.service.support.Json;
import java.math.*;
import java.util.*;

/** Whole-cohort statistics, never calculated from a paginated screen or drawn from random samples. */
final class AnalyticsProjection {
    private AnalyticsProjection() { }
    static Map<String,Object> project(List<AnalyticsPlayer> players,String domain,List<AnalyticsMetric> axes,boolean per90,int minMinutes,String position,String team) {
        List<Map<String,Object>> points=new ArrayList<>(),excluded=new ArrayList<>();int eligible=0;
        String[] names={"x","y","z"},suffix={"X","Y","Z"};
        for(AnalyticsPlayer player:players) {
            String reason=null;
            if(position!=null&&!position.equals(player.position))reason="POSITION_FILTER";
            else if(team!=null&&!player.teamIds.contains(team))reason="TEAM_FILTER";
            else if("REAL".equals(domain)&&minMinutes>0&&player.minutes==null)reason="MINUTES_UNKNOWN";
            else if("REAL".equals(domain)&&player.minutes!=null&&player.minutes.compareTo(BigDecimal.valueOf(minMinutes))<0)reason="BELOW_MIN_MINUTES";
            if(reason!=null){excluded.add(Json.map("id",player.id,"name",player.name,"reason",reason));continue;}
            eligible++;
            Map<String,Object> point=Json.map("id",player.id,"name",player.name,"position",player.position,"teamIds",player.teamIds,
                "teamNames",player.teamNames,"minutes",player.minutes,"minutesSource",player.minutesSource);
            List<String> reasons=new ArrayList<>();
            for(int axis=0;axis<axes.size();axis++) {
                AnalyticsMetric metric=axes.get(axis);AnalyticsPlayer.Cell cell=player.metrics.get(metric.code);
                BigDecimal value=cell==null?null:cell.value(per90);
                if(value==null){reason="MISSING_"+names[axis].toUpperCase(Locale.ROOT)+":"+metric.code;break;}
                point.put(names[axis],value);Map<String,Object> coverage=cell.coverage(per90);point.put("coverage"+suffix[axis],coverage);
                if("PARTIAL".equals(coverage.get("quality")))reasons.add(metric.label+"仅覆盖"+coverage.get("knownRows")+"/"+coverage.get("totalRows")+"条来源记录");
            }
            if(reason!=null){excluded.add(Json.map("id",player.id,"name",player.name,"reason",reason));continue;}
            point.put("reasons",reasons);points.add(point);
        }
        points.sort((a,b)->a.get("id").toString().compareTo(b.get("id").toString()));
        Map<String,Object> summary=Json.map("eligible",eligible,"total",players.size(),"valid",points.size(),"minMinutes",minMinutes,
            "percentileDefinition","ascending_midrank_100*(less+equal/2)/valid","cohortDefinition","all_filtered_players_with_every_selected_axis_known",
            "minuteFilterDefinition","FPL_R2_minutes_else_PL_R4_minutes; per90_denominator_always_same_source_and_known_metric_rows",
            "representativeDefinition","beneficial_axis_extremes_HIGH_max_LOW_min_plus_percentile_median;NEUTRAL_not_ranked_as_better");
        for(int axis=0;axis<axes.size();axis++) {
            String name=names[axis];List<BigDecimal> values=new ArrayList<>();for(Map<String,Object> point:points)values.add((BigDecimal)point.get(name));
            Collections.sort(values);summary.put("median"+suffix[axis],median(values));
            Map<BigDecimal,Double> percentiles=new TreeMap<>();
            for(int start=0;start<values.size();) {
                int end=start+1;while(end<values.size()&&values.get(start).compareTo(values.get(end))==0)end++;
                percentiles.put(values.get(start),100.0*(start+(end-start)/2.0)/values.size());start=end;
            }
            for(Map<String,Object> point:points) {
                double percentile=percentiles.get((BigDecimal)point.get(name));point.put("percentile"+suffix[axis],BigDecimal.valueOf(percentile).setScale(2,RoundingMode.HALF_UP));
                @SuppressWarnings("unchecked") List<String> reasons=(List<String>)point.get("reasons");
                AnalyticsMetric metric=axes.get(axis);double benefit="LOW".equals(metric.direction)?100-percentile:percentile;
                if("NEUTRAL".equals(metric.direction)) {
                    if(percentile>=90||percentile<=10)reasons.add(metric.label+"处于群体"+(percentile>=90?"较高":"较低")+"数值端（不作优劣判断）");
                } else if(benefit>=90)reasons.add(metric.label+"位于群体有利端前10%（"+("LOW".equals(metric.direction)?"较低":"较高")+"值更有利）");
                else if(benefit<=10)reasons.add(metric.label+"处于群体另一端（此项"+("LOW".equals(metric.direction)?"较低":"较高")+"值更有利）");
            }
        }
        return Json.map("points",points,"excluded",excluded,"summary",summary,"representativeIds",representatives(points,axes));
    }
    private static BigDecimal median(List<BigDecimal> sorted) {
        int n=sorted.size();if(n==0)return null;
        return n%2==1?sorted.get(n/2):sorted.get(n/2-1).add(sorted.get(n/2)).divide(BigDecimal.valueOf(2));
    }
    private static List<String> representatives(List<Map<String,Object>> points,List<AnalyticsMetric> metrics) {
        LinkedHashSet<String> ids=new LinkedHashSet<>();if(points.isEmpty())return new ArrayList<>(ids);
        String[] axes={"x","y","z"};
        for(int axis=0;axis<metrics.size();axis++) {
            String key=axes[axis];Map<String,Object> low=points.get(0),high=points.get(0);
            for(Map<String,Object> point:points) {
                BigDecimal value=(BigDecimal)point.get(key);
                if(value.compareTo((BigDecimal)low.get(key))<0)low=point;
                if(value.compareTo((BigDecimal)high.get(key))>0)high=point;
            }
            if("HIGH".equals(metrics.get(axis).direction))ids.add(high.get("id").toString());
            else if("LOW".equals(metrics.get(axis).direction))ids.add(low.get("id").toString());
        }
        Map<String,Object> center=null;double closest=Double.POSITIVE_INFINITY;
        for(Map<String,Object> point:points) {
            double distance=0;for(String key:new String[]{"percentileX","percentileY","percentileZ"})if(point.containsKey(key)) {
                double value=((Number)point.get(key)).doubleValue()-50;distance+=value*value;
            }
            if(distance<closest){center=point;closest=distance;}
        }
        if(center!=null)ids.add(center.get("id").toString());return new ArrayList<>(ids);
    }
}
