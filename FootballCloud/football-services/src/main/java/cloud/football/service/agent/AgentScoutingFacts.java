package cloud.football.service.agent;

import cloud.football.domain.DomainException;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;
import java.math.BigDecimal;
import java.util.*;

/** The model selects queries. All published scouting facts and comparisons are computed here. */
public final class AgentScoutingFacts {
 private AgentScoutingFacts(){}
 public static final String VERSION="SCOUTING_FACTS_V2";
 static final Map<String,String> LABELS=new LinkedHashMap<String,String>();
 static {
  LABELS.put("overallrating","FC总评");LABELS.put("potential","FC潜力");LABELS.put("simulatedValuation","模拟估值");LABELS.put("annualSalary","项目年薪");LABELS.put("contractDaysRemaining","合同剩余天数");LABELS.put("gameContractEndYear","FC快照到期年份（仅年份）");LABELS.put("releaseClauseAmount","模拟解约金");
 }
 static BigDecimal value(JsonNode p,String field){
  JsonNode n=cloud.football.ingestion.game.GameFieldDictionary.approved().containsKey(field)?p.path("gameAttributes").path(field):p.path(field);
  if(cloud.football.ingestion.game.GameFieldDictionary.approved().containsKey(field)&&!n.isNumber())return null;
  if(n.isMissingNode()||n.isNull()||n.isBoolean()||!n.isNumber()&&!n.isTextual()||n.asText().trim().isEmpty())return null;
  try{return new BigDecimal(n.asText());}catch(NumberFormatException e){return null;}
 }
 static String number(BigDecimal n){return n.stripTrailingZeros().toPlainString();}
 static String amount(JsonNode p,String field){BigDecimal n=value(p,field);return n==null?"未知":number(n)+(Arrays.asList("simulatedValuation","annualSalary","cashBalance","availableBudget","reservedObligations").contains(field)?" GBP":"");}
 static String name(JsonNode p,int index){return p.path("name").asText("未命名球员")+"（本次序号"+(index+1)+"）";}
 static String label(String field){return cloud.football.ingestion.game.GameFieldDictionary.approved().containsKey(field)?AgentScoutingMetrics.label(field):LABELS.get(field);}
 static LinkedHashMap<String,String> fields(JsonNode report){LinkedHashMap<String,String> out=new LinkedHashMap<String,String>();if(report.path("focusMetricCodes").isArray())for(String code:AgentScoutingMetrics.codes(report.get("focusMetricCodes")))out.put(code,label(code));else{out.put("overallrating",LABELS.get("overallrating"));out.put("potential",LABELS.get("potential"));}out.put("simulatedValuation",LABELS.get("simulatedValuation"));out.put("annualSalary",LABELS.get("annualSalary"));return out;}
 static void line(ObjectNode out,String kind,String text){out.withArray("claims").addObject().put("kind",kind).put("text",text);}
 static void extrema(ObjectNode out,JsonNode rows,String field,boolean higher){
  BigDecimal best=null;int known=0;List<String> winners=new ArrayList<String>();ArrayNode ids=Json.MAPPER.createArrayNode();
  for(int i=0;i<rows.size();i++){JsonNode p=rows.get(i);BigDecimal v=value(p,field);if(v==null)continue;known++;int relation=best==null?1:(higher?v.compareTo(best):best.compareTo(v));if(relation>0){best=v;winners.clear();ids.removeAll();}if(relation>=0){winners.add(name(p,i));ids.add(p.path("id").asText());}}
  if(best==null)return;
  String label=label(field),unit=Arrays.asList("simulatedValuation","annualSalary").contains(field)?" GBP":"";
  String text="本次读取的"+rows.size()+"人中，已知"+label+"的有"+known+"人；"+label+(higher?"最高":"最低")+"的是"+String.join("、",winners)+"，"+(winners.size()>1?"均为":"为")+number(best)+unit+"。";
  ObjectNode claim=out.withArray("claims").addObject();claim.put("kind","extreme").put("field",field).put("direction",higher?"MAX":"MIN").put("knownCount",known).put("value",best).put("text",text).set("playerIds",ids);
 }
 static void compare(ObjectNode out,JsonNode rows,Map<String,String> fields){
  if(rows.size()<2)return;
  JsonNode left=rows.get(0);
  for(int i=1;i<rows.size();i++)for(String field:fields.keySet()){
   JsonNode right=rows.get(i);BigDecimal a=value(left,field),b=value(right,field);String label=fields.get(field);
   if(a==null||b==null){line(out,"unknown",name(left,0)+"与"+name(right,i)+"的"+label+"存在未知值，不能比较高低。");continue;}
   int relation=a.compareTo(b);BigDecimal difference=a.subtract(b).abs();String unit=Arrays.asList("simulatedValuation","annualSalary").contains(field)?" GBP":"";
   String text=name(left,0)+"的"+label+"为"+number(a)+unit+"，"+name(right,i)+"为"+number(b)+unit+"；"+(relation==0?"两者相同。":"前者比后者"+(relation>0?"高":"低")+number(difference)+unit+"。");
   out.withArray("claims").addObject().put("kind","comparison").put("field",field).put("leftPlayerId",left.path("id").asText()).put("rightPlayerId",right.path("id").asText()).put("leftValue",a).put("rightValue",b).put("difference",difference).put("relation",relation==0?"EQ":relation>0?"GT":"LT").put("text",text);
  }
 }
 static void criteria(ObjectNode out,JsonNode r){
  Map<String,String> labels=new LinkedHashMap<String,String>();
  labels.put("simulatedValueMin","模拟估值下限（GBP）");labels.put("simulatedValueMax","模拟估值上限（GBP）");labels.put("overallMin","总评下限");labels.put("overallMax","总评上限");labels.put("potentialMin","潜力下限");labels.put("potentialMax","潜力上限");labels.put("salaryMin","年薪下限（GBP）");labels.put("salaryMax","年薪上限（GBP）");labels.put("ageMin","年龄下限");labels.put("ageMax","年龄上限");labels.put("position","位置");labels.put("positions","位置");labels.put("q","关键词");labels.put("keyword","关键词");labels.put("contractStatus","合同状态");labels.put("originType","资料来源");labels.put("clubId","指定球队");labels.put("leagueId","指定联赛");labels.put("attributeCode","项目能力指标");labels.put("minValue","指标下限");labels.put("maxValue","指标上限");labels.put("ranges","能力区间");labels.put("contractDaysMin","合同剩余天数下限");labels.put("contractDaysMax","合同剩余天数上限");labels.put("gameContractEndYearMin","FC快照到期年份下限");labels.put("gameContractEndYearMax","FC快照到期年份上限");labels.put("releaseClauseMin","模拟解约金下限（GBP）");labels.put("releaseClauseMax","模拟解约金上限（GBP）");
  labels.put("birthDateMin","生日下限");labels.put("birthDateMax","生日上限");labels.put("gameJoinDateMin","FC原球队入队日期下限");labels.put("gameJoinDateMax","FC原球队入队日期上限");labels.put("preferredFoot","惯用脚");
  List<String> parts=new ArrayList<String>();for(Map.Entry<String,String> e:labels.entrySet())if(r.path("criteria").has(e.getKey())&&!Arrays.asList("attributeCode","minValue","maxValue","ranges").contains(e.getKey()))parts.add(e.getValue()+"："+("preferredFoot".equals(e.getKey())?AgentProjectAnswers.display(r.path("criteria"),"preferredFoot"):r.path("criteria").path(e.getKey()).asText()));
  JsonNode criteria=r.path("criteria");if(criteria.has("attributeCode")){String code=criteria.path("attributeCode").asText();String lower=criteria.path("minValue").asText(""),upper=criteria.path("maxValue").asText("");parts.add(AgentScoutingMetrics.label(code)+(lower.isEmpty()&&upper.isEmpty()?"须有已知值":(lower.isEmpty()?"":"至少"+lower)+(upper.isEmpty()?"":"、至多"+upper)));}
  if(criteria.has("ranges"))for(cloud.football.service.support.ApprovedAttributeRange range:cloud.football.service.support.ApprovedAttributeRange.parse(criteria.path("ranges").asText(),99,false))parts.add(AgentScoutingMetrics.label(range.code)+(range.min==null?"":"至少"+number(range.min))+(range.max==null?"":"、至多"+number(range.max)));
  if(!parts.isEmpty())line(out,"criteria","本轮筛选条件："+String.join("；",parts)+"。");
 }
 public static ObjectNode explain(JsonNode report){
  ObjectNode out=Json.MAPPER.createObjectNode();out.put("version",VERSION).put("reportId",report.path("reportId").asText()).put("latestUserSequence",report.path("latestUserSequence").asInt()).put("source","PROJECT_DATA");out.putArray("claims");
  JsonNode rows=report.path("players"),meta=report.path("meta");String kind=report.path("reportType").asText();
  line(out,"scope","以下解释依据本轮读取的项目数据。"+report.path("scope").asText());
  LinkedHashMap<String,String> fields=fields(report);List<String> focused=new ArrayList<String>();for(String code:fields.keySet())if(cloud.football.ingestion.game.GameFieldDictionary.approved().containsKey(code))focused.add(label(code));if(!focused.isEmpty())line(out,"metric_focus","本轮关注的FC指标："+String.join("、",focused)+"；不合成分组总分，不以门将能力字段推断球员位置。");
  if("squad_analysis".equals(kind)){
   JsonNode summary=report.path("summary"),finance=report.path("finance");
   line(out,"coverage","当前球队共"+summary.path("totalPlayers").asInt()+"人，本次读取"+summary.path("observedPlayers").asInt()+"人"+(summary.path("complete").asBoolean()?"，名单已全部读取。":"，统计只代表已读样本。"));
   line(out,"mean","已知总评的有"+summary.path("knownOverallCount").asInt()+"人，均值为"+amount(summary,"meanKnownOverall")+"。");
   List<String> contracts=new ArrayList<String>();Iterator<String> states=summary.path("contractCounts").fieldNames();while(states.hasNext()){String state=states.next();contracts.add(("CONTRACTED".equals(state)?"已签约":"UNKNOWN".equals(state)?"合同状态未知":state)+summary.path("contractCounts").path(state).asInt()+"人");}if(!contracts.isEmpty())line(out,"contracts",String.join("，",contracts)+"。");
   line(out,"finance","现金余额"+amount(finance,"cashBalance")+"，预留义务"+amount(finance,"reservedObligations")+"，可用预算"+amount(finance,"availableBudget")+"；账户余额不是支出授权。");
   if(report.path("squadAssessment").isObject()){
    JsonNode assessment=report.path("squadAssessment");line(out,"position",assessment.path("coverageText").asText());
    for(JsonNode recommendation:assessment.path("recommendations")){ObjectNode claim=out.withArray("claims").addObject();claim.put("kind","squad_advice").put("text",recommendation.path("text").asText()).set("evidence",recommendation);}
    line(out,"squad_basis",assessment.path("basis").asText());
   }else if(summary.path("knownPositions").size()==0)line(out,"position","本次读取的球员位置全部未知，无法判断具体位置短板；不按姓名或阵型补值。");
   else line(out,"position","位置统计只涵盖项目已知资料，多位置球员可计入多组，不能据此推断未知球员的位置或整队短板。");
   if(!report.path("squadAssessment").isObject())for(String code:fields.keySet())if(cloud.football.ingestion.game.GameFieldDictionary.approved().containsKey(code)&&!"overallrating".equals(code)){JsonNode stats=report.path("metricStatistics").path(code);if(stats.isObject()){line(out,"metric_mean",label(code)+"已知"+stats.path("knownCount").asInt()+"人、未知"+stats.path("missingCount").asInt()+"人，已知均值"+(stats.path("mean").isNull()?"未知":stats.path("mean").asText())+"。");extrema(out,rows,code,true);extrema(out,rows,code,false);}}
  }else{
   criteria(out,report);
   line(out,"pagination","本次展示"+rows.size()+"人，符合本次范围共"+meta.path("total").asInt()+"人"+("candidates".equals(kind)?"，第"+meta.path("page").asInt()+"页／共"+meta.path("totalPages").asInt()+"页，本页之后还剩"+meta.path("remainingAfterPage").asInt()+"人。":"；按指定球员顺序比较，不代表全市场排名。"));
   if(rows.size()==0)line(out,"empty","没有符合本轮条件的候选，未自动放宽筛选，也未沿用之前的名单。");
   else{
    boolean bioFocus=false;for(String key:Arrays.asList("birthDateMin","birthDateMax","gameJoinDateMin","gameJoinDateMax","preferredFoot"))bioFocus|=report.path("criteria").has(key);if(bioFocus)for(JsonNode player:rows)line(out,"biography",player.path("name").asText()+"：生日 "+AgentProjectAnswers.display(player,"birthDate")+"；FC原球队入队日期 "+AgentProjectAnswers.display(player,"gameJoinDate")+"；惯用脚 "+AgentProjectAnswers.display(player,"preferredFoot")+"；年龄 "+AgentProjectAnswers.display(player,"age")+"（手工模拟资料优先，否则按生日与电脑系统日期计算）。");
    String sort=meta.path("sortBy").asText();String label="simulatedValue".equals(sort)?"模拟估值":"salary".equals(sort)?"项目年薪":"age".equals(sort)?"项目年龄":"name".equals(sort)?"姓名":"club".equals(sort)?"球队":"birthDate".equals(sort)?"生日":"gameJoinDate".equals(sort)?"FC原球队入队日期":"preferredFoot".equals(sort)?"惯用脚":label(sort);if(label==null)label=sort;
    if("candidates".equals(kind))line(out,"ordering","本次按"+label+("desc".equals(meta.path("sortDirection").asText())?"从高到低":"从低到高")+"排序；同分顺序仅保持翻页稳定，不表示推荐优劣。");
    for(String field:fields.keySet())extrema(out,rows,field,!Arrays.asList("simulatedValuation","annualSalary").contains(field));
    compare(out,rows,fields);
    line(out,"recommendation","取舍依据：按你关注的具体FC指标分别比较已知值，较低模拟估值仅代表项目估值上的差别。不同指标的优势可能属于不同球员，不能将一项优势外推为全面更强；未生成综合评分，也未将同分序号作为优势。");
   }
  }
  List<String> gaps=new ArrayList<String>();Map<String,String> missing=new LinkedHashMap<String,String>();missing.put("position","位置");missing.put("age","年龄");missing.put("annualSalary","年薪");missing.put("overallrating","总评");missing.put("potential","潜力");for(Map.Entry<String,String> e:missing.entrySet()){int n=report.path("missingCounts").path(e.getKey()).asInt();if(n>0)gaps.add(e.getValue()+n+"人未知");}if(!gaps.isEmpty())line(out,"missing","本次资料缺口："+String.join("；",gaps)+"。未知字段不参与高低判断，无法据此断言位置适配、年轻或合同风险低。");
  List<String> extraGaps=new ArrayList<String>();for(String field:fields.keySet())if(!AgentScoutingMetrics.BASE.contains(field)&&report.path("metricMissingCounts").path(field).asInt()>0)extraGaps.add(label(field)+report.path("metricMissingCounts").path(field).asInt()+"人未知");if(!extraGaps.isEmpty())line(out,"metric_missing","关注指标的资料缺口："+String.join("；",extraGaps)+"；未知值不填0、不用于比较高低。");
  line(out,"limits","模拟估值不是卖方要价或成交价，潜力减总评仅为算术差；本次分析不构成报价或支出授权。");
  StringBuilder text=new StringBuilder();for(JsonNode claim:out.path("claims")){if(text.length()>0)text.append('\n');text.append(claim.path("text").asText());}out.put("text",text.toString());return out;
 }
 public static String clarify(String question){
  if("GOAL".equals(question))return "这次选人你更看重当前总评、项目潜力，还是较低的模拟估值？";
  if("VALUE_CAP".equals(question))return "模拟估值上限仅用于筛选，不构成交易支出授权；你希望设为多少英镑？";
  if("PLAYER_CHOICE".equals(question))return "你希望比较哪些球员？可以说姓名，或指出上次名单中的序号；我会重新读取他们的当前项目数据。";
  if("POSITION_MISSING".equals(question))return "项目位置资料不足时，你希望按已知总评或潜力筛选，还是允许联网核对公开位置资料作为辅助？";
  if("TRADE_TERMS".equals(question))return "若要开始交易，请明确目标球员、现金总承诺上限、年薪上限、合同年限，以及是否允许分期或附加条款。";
  if("NEXT_STEP".equals(question))return "你希望继续翻页、修改筛选条件，还是指定球员比较？";
  throw new DomainException("INVALID_INPUT","请使用已开放的球探澄清问题类型");
 }
}
