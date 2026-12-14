package cloud.football.service.analytics;

import cloud.football.domain.DomainException;
import cloud.football.ingestion.game.GameFieldDictionary;
import cloud.football.service.support.Json;
import java.util.*;

/** Explicitly separated source definitions. No FPL value is an official PL value or FC rating. */
public final class AnalyticsMetric {
    public final String code,label,source,unit,direction,rawCode;
    public final boolean per90;
    private AnalyticsMetric(String code,String label,String source,String raw,String unit,String direction,boolean per90) {
        this.code=code;this.label=label;this.source=source;this.rawCode=raw;this.unit=unit;this.direction=direction;this.per90=per90;
    }
    private static final Map<String,AnalyticsMetric> REAL=new LinkedHashMap<>(),GAME=new LinkedHashMap<>();
    static {
        fpl("appearancesMinutesPositive","出场（分钟大于0）",null,"场","NEUTRAL",false);
        fpl("minutes","出场分钟",null,"分钟","NEUTRAL",false);
        fpl("goals","进球",null,"球","HIGH",true);fpl("fplAssists","FPL助攻",null,"次","HIGH",true);
        fpl("starts","首发",null,"场","NEUTRAL",true);fpl("ownGoals","乌龙球",null,"球","LOW",true);
        fpl("yellowCards","黄牌",null,"张","LOW",true);fpl("redCards","红牌",null,"张","LOW",true);
        fpl("saves","扑救",null,"次","HIGH",true);fpl("fplCleanSheets","FPL零封",null,"场","HIGH",true);
        fpl("expectedGoals","FPL预期进球","expected_goals","球","HIGH",true);
        fpl("expectedAssists","FPL预期助攻","expected_assists","次","HIGH",true);
        fpl("expectedGoalInvolvements","FPL预期进球参与","expected_goal_involvements","次","HIGH",true);
        fpl("expectedGoalsConceded","FPL预期失球","expected_goals_conceded","球","LOW",true);
        fpl("goalsConceded","FPL失球","goals_conceded","球","LOW",true);
        fpl("penaltiesSaved","扑出点球","penalties_saved","次","HIGH",true);
        fpl("penaltiesMissed","罚失点球","penalties_missed","次","LOW",true);
        fpl("bonus","FPL奖励分","bonus","分","HIGH",true);fpl("totalPoints","FPL积分","total_points","分","HIGH",true);
        fpl("bps","FPL BPS","bps","分","HIGH",true);
        fpl("clearancesBlocksInterceptions","FPL解围封堵拦截","clearances_blocks_interceptions","次","HIGH",true);
        fpl("recoveries","FPL球权回收","recoveries","次","HIGH",true);
        fpl("tackles","FPL抢断","tackles","次","HIGH",true);
        fpl("defensiveContribution","FPL防守贡献","defensive_contribution","次","HIGH",true);
        pl("plGoals","PL进球","goals","球","HIGH",true);pl("plGoalAssists","PL助攻","goalAssists","次","HIGH",true);
        pl("plAppearances","PL出场","appearances","场","NEUTRAL",false);pl("plMinutes","PL出场分钟","timePlayed","分钟","NEUTRAL",false);
        pl("plStarts","PL首发","starts","场","NEUTRAL",true);pl("plExpectedGoals","PL预期进球","expectedGoals","球","HIGH",true);
        pl("plExpectedAssists","PL预期助攻","expectedAssists","次","HIGH",true);
        pl("plTotalShots","PL射门","totalShots","次","HIGH",true);pl("plShotsOnTarget","PL射正（含进球）","shotsOnTargetIncGoals","次","HIGH",true);
        pl("plTotalPasses","PL传球","totalPasses","次","HIGH",true);pl("plKeyPasses","PL关键传球尝试","keyPassesAttemptAssists","次","HIGH",true);
        pl("plTotalTackles","PL抢断","totalTackles","次","HIGH",true);pl("plInterceptions","PL拦截","interceptions","次","HIGH",true);
        pl("plSuccessfulDribbles","PL成功盘带","successfulDribbles","次","HIGH",true);pl("plSavesMade","PL扑救","savesMade","次","HIGH",true);
        pl("plCleanSheets","PL零封","cleanSheets","场","HIGH",true);pl("plYellowCards","PL黄牌","yellowCards","张","LOW",true);
        pl("plRedCards","PL红牌","totalRedCards","张","LOW",true);
        pl("plLeftSidePasses","PL向左传球","leftsidePasses","次","NEUTRAL",true);
        pl("plRightSidePasses","PL向右传球","rightsidePasses","次","NEUTRAL",true);
        pl("plForwardPasses","PL向前传球","forwardPasses","次","NEUTRAL",true);
        pl("plBackwardPasses","PL回传","backwardPasses","次","NEUTRAL",true);
        pl("plPassesOwnHalf","PL本方半场成功传球","successfulPassesOwnHalf","次","NEUTRAL",true);
        pl("plPassesOppositionHalf","PL对方半场成功传球","successfulPassesOppositionHalf","次","NEUTRAL",true);
        pl("plTouchesOppositionBox","PL对方禁区触球","totalTouchesInOppositionBox","次","HIGH",true);
        for(GameFieldDictionary.Definition definition:GameFieldDictionary.approved().values())
            GAME.put(definition.code,new AnalyticsMetric(definition.code,definition.label,"FC26_DIRECT",definition.code,"能力值","HIGH",false));
    }
    private static void fpl(String code,String label,String raw,String unit,String direction,boolean per90){REAL.put(code,new AnalyticsMetric(code,label,"FPL_R2",raw,unit,direction,per90));}
    private static void pl(String code,String label,String raw,String unit,String direction,boolean per90){REAL.put(code,new AnalyticsMetric(code,label,"PL_R4",raw,unit,direction,per90));}
    public static Collection<AnalyticsMetric> metrics(String domain){return Collections.unmodifiableCollection(("REAL".equals(domain)?REAL:GAME).values());}
    public static AnalyticsMetric require(String domain,String code) {
        AnalyticsMetric metric=("REAL".equals(domain)?REAL:GAME).get(code);
        if(metric==null)throw new DomainException("UNSUPPORTED_METRIC","该数据域不支持指标: "+code);return metric;
    }
    public Map<String,Object> view(){return Json.map("code",code,"label",label,"source",source,"unit",unit,"direction",direction,"per90",per90);}
}
