package cloud.football.service.analytics;

import cloud.football.ingestion.game.GameFieldDictionary;
import cloud.football.persistence.game.*;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.*;

/** Snapshot-local FC values only. Raw position codes remain uninterpreted. */
final class GameAnalyticsLoader {
    private GameAnalyticsLoader() { }
    static List<AnalyticsPlayer> load(GameRepository game,String snapshot) {
        Map<String,String> teams=new HashMap<>(),rosters=new HashMap<>();
        for(GameTeamSnapshot team:game.teamSnapshots(snapshot))teams.put(team.gameTeamId,RealAnalyticsLoader.parse(team.rawJson).path("teamname").asText());
        for(GameRosterSnapshot roster:game.rosterSnapshots(snapshot))rosters.put(roster.gamePlayerId,roster.gameTeamId);
        Map<String,Map<String,AnalyticsPlayer.Cell>> values=new HashMap<>();String prefix=GameFieldDictionary.VERSION+":";
        for(GameAttributeValue value:game.numericValues(snapshot)) {
            if(!value.gamePlayerId.startsWith("GAME:FC26:PLAYER:")||!value.definitionId.startsWith(prefix)||!"PRESENT".equals(value.quality))continue;
            String code=value.definitionId.substring(prefix.length());
            if(!GameFieldDictionary.approved().containsKey(code)||value.numericValue==null||value.numericValue.signum()<0||value.numericValue.compareTo(BigDecimal.valueOf(100))>0)continue;
            values.computeIfAbsent(value.gamePlayerId,k->new LinkedHashMap<>()).put(code,new AnalyticsPlayer.Cell(value.numericValue,null,null,1,1,0));
        }
        List<AnalyticsPlayer> result=new ArrayList<>();
        for(GamePlayerSnapshot row:game.playerSnapshots(snapshot)) {
            if(!row.gamePlayerId.startsWith("GAME:FC26:PLAYER:"))continue;
            JsonNode raw=RealAnalyticsLoader.parse(row.rawJson);Map<String,String> membership=new LinkedHashMap<>();String team=rosters.get(row.gamePlayerId);
            if(team!=null)membership.put(team,teams.getOrDefault(team,team));
            result.add(new AnalyticsPlayer(row.gamePlayerId,raw.path("player_name").asText(row.gamePlayerId),"UNKNOWN",membership,null,null,
                values.getOrDefault(row.gamePlayerId,Collections.emptyMap())));
        }
        return Collections.unmodifiableList(result);
    }
}
