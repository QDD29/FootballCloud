package cloud.football.service.real;

import cloud.football.persistence.real.RealPlayerMatch;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Audited, package-scoped corrections; source grouping and source metrics are immutable. */
final class HistoricalAttribution {
    private static final Map<String,String[]> RULES=load();
    private HistoricalAttribution() { }
    static boolean apply(RealPlayerMatch stat,Set<String> participantCodes) {
        String[] rule=RULES.get(stat.packageHash+"|"+stat.playerId+"|"+stat.matchId);
        if(rule==null)return false;
        String prior=emptyNull(rule[4]),target=emptyNull(rule[6]);
        if(!Objects.equals(stat.sourceGroupingTeamId,rule[3])||!Objects.equals(stat.matchTeamId,prior)||!Objects.equals(stat.attributionQuality,rule[5]))
            throw new IllegalStateException("Historical attribution source guard failed: "+stat.playerId+"/"+stat.matchId);
        if(target!=null&&!participantCodes.contains(target.substring(target.lastIndexOf(':')+1)))
            throw new IllegalStateException("Historical attribution is not a fixture participant");
        stat.matchTeamId=target;stat.attributionQuality=rule[7];return true;
    }
    private static String emptyNull(String value){return value.isEmpty()?null:value;}
    private static Map<String,String[]> load() {
        Map<String,String[]> rules=new LinkedHashMap<>();
        try(BufferedReader reader=new BufferedReader(new InputStreamReader(HistoricalAttribution.class.getResourceAsStream("/real/historical-attribution.tsv"),StandardCharsets.UTF_8))) {
            String line;
            while((line=reader.readLine())!=null) {
                if(line.startsWith("#")||line.isEmpty())continue;
                String[] r=line.split("\\t",-1);
                if(r.length!=9||r[8].isEmpty()||!r[0].matches("[0-9a-f]{64}"))throw new IllegalStateException("Invalid historical attribution evidence");
                if(rules.put(r[0]+"|"+r[1]+"|"+r[2],r)!=null)throw new IllegalStateException("Duplicate historical attribution rule");
            }
        }catch(Exception ex){throw new IllegalStateException("Cannot load reviewed historical attribution",ex);}
        return rules;
    }
}
