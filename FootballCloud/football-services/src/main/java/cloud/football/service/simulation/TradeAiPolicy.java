package cloud.football.service.simulation;

import cloud.football.domain.DomainException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;

/** Explanatory simulation policy. Scores and events never move money or player ownership. */
public final class TradeAiPolicy {
 public static final String RULE_VERSION="TRADE_AI_POLICY_V1";
 public static final String SOURCE="SIMULATED";
 public static final int MAX_CLUB_ROUNDS=3,MAX_CONTRACT_ROUNDS=2,MAX_EXCHANGE_PLAYERS=2,MAX_INSTALLMENTS=4;
 public static final BigDecimal DEFAULT_BUDGET=new BigDecimal("100000000.00"),DISCOUNT_RATE=new BigDecimal("0.05"),SALARY_RATE=new BigDecimal("0.08");
 private TradeAiPolicy(){}

 public static final class Score {
  public final int score;
  public final String label,labelZh,source=SOURCE,ruleVersion=RULE_VERSION,explanation;
  public final boolean missingDefault;
  public final Map<String,Object> factors;
  private Score(int score,boolean missing,String explanation,Map<String,Object> factors){
   this.score=Math.max(0,Math.min(100,score));this.missingDefault=missing;this.explanation=explanation;
   int tier=this.score<20?0:this.score<40?1:this.score<60?2:this.score<80?3:4;
   this.label=new String[]{"VERY_LOW","LOW","NEUTRAL","HIGH","VERY_HIGH"}[tier];
   this.labelZh=new String[]{"很低","较低","中等","较高","很高"}[tier];
   this.factors=Collections.unmodifiableMap(new LinkedHashMap<String,Object>(factors));
  }
 }

 /** Quoted target is the main anchor; the valuation is a secondary fairness anchor. */
 public static Score sellingWillingness(BigDecimal valuation,BigDecimal target,BigDecimal effective,String personality){
  nonnegative(valuation,"valuation");nonnegative(target,"target");
  BigDecimal anchor=positive(target)?target:positive(valuation)?valuation:null;
  Map<String,Object> factors=new LinkedHashMap<String,Object>();
  if(anchor==null||effective==null)return new Score(50,true,
    "缺少模拟估值、目标价或有效报价，出售意愿暂按中性展示。",factors);
  BigDecimal targetRatio=effective.divide(anchor,8,RoundingMode.HALF_UP);
  BigDecimal valueRatio=positive(valuation)?effective.divide(valuation,8,RoundingMode.HALF_UP):targetRatio;
  BigDecimal blended=targetRatio.multiply(new BigDecimal("0.75")).add(valueRatio.multiply(new BigDecimal("0.25")));
  int adjustment="HARDLINE".equals(personality)?-10:"FINANCE_DRIVEN".equals(personality)?10:
    "TALENT_DEVELOPER".equals(personality)?-4:"RELATIONSHIP_DRIVEN".equals(personality)?5:0;
  factors.put("targetRatio",targetRatio);factors.put("valuationRatio",valueRatio);
  factors.put("personality",personality==null?"UNKNOWN":personality);factors.put("personalityAdjustment",adjustment);
  BigDecimal score=new BigDecimal("65").add(blended.subtract(BigDecimal.ONE).multiply(new BigDecimal("80"))).add(BigDecimal.valueOf(adjustment));
  return new Score(bounded(score),false,
    "模拟意愿按报价相对目标价（75%）、相对规则估值（25%）及俱乐部模拟性格计算，不代表真实出售意愿。",factors);
 }

 /** Uses the same explicit role salary factors as the deterministic contract rules. */
 public static Score playerInterest(BigDecimal annualSalary,BigDecimal valuation,String role,Integer years){
  nonnegative(annualSalary,"annualSalary");nonnegative(valuation,"valuation");
  if(years!=null&&(years<1||years>5))throw invalid("years须为1至5年或缺失");
  Map<String,Object> factors=new LinkedHashMap<String,Object>();
  if(annualSalary==null||!positive(valuation))return new Score(50,true,
    "缺少模拟年薪或规则估值，加盟兴趣暂按中性展示，不推测球员真实偏好。",factors);
  BigDecimal roleFactor="CORE".equals(role)?new BigDecimal("0.85"):"ROTATION".equals(role)?new BigDecimal("1.15"):
    "BENCH".equals(role)?new BigDecimal("1.30"):BigDecimal.ONE;
  BigDecimal expected=java.util.Arrays.asList("CORE","STARTER","ROTATION","BENCH").contains(role)?TradeMath.contractTarget(valuation,role):valuation.multiply(SALARY_RATE);
  BigDecimal salaryRatio=annualSalary.divide(expected,8,RoundingMode.HALF_UP);
  int durationAdjustment=years==null?0:(years-3)*2;
  factors.put("expectedAnnualSalary",expected.setScale(2,RoundingMode.HALF_UP));
  factors.put("salaryRatio",salaryRatio);factors.put("role",role==null?"UNKNOWN":role);
  factors.put("roleFactor",roleFactor);factors.put("contractYears",years);factors.put("durationAdjustment",durationAdjustment);
  BigDecimal score=new BigDecimal("65").add(salaryRatio.subtract(BigDecimal.ONE).multiply(new BigDecimal("55"))).add(BigDecimal.valueOf(durationAdjustment));
  return new Score(bounded(score),false,
    "模拟兴趣根据年薪相对规则预期、承诺角色及合同年限计算；年限仅作轻微规则调整，不代表真实球员偏好。",factors);
 }

 public static final class MarketEvent {
  public final String type,source=SOURCE,ruleVersion=RULE_VERSION,explanation;
  public final BigDecimal priceMultiplier,agentFeeRate;
  public final int willingnessDelta;
  public final long randomSeed;
  public final boolean applied=false;
  private MarketEvent(String type,BigDecimal price,BigDecimal agent,int willingness,long seed,String explanation){
   this.type=type;this.priceMultiplier=price;this.agentFeeRate=agent;this.willingnessDelta=willingness;
   this.randomSeed=seed;this.explanation=explanation;
  }
 }

 /** Reproducible bounded suggestions only. The caller must separately negotiate and settle. */
 public static MarketEvent marketEvent(long seed){
  Random random=new Random(seed);int type=random.nextInt(3);
  if(type==0)return new MarketEvent("COMPETING_OFFER",BigDecimal.valueOf(103+random.nextInt(10),2),new BigDecimal("0.00"),
    -(4+random.nextInt(9)),seed,"模拟竞争报价：建议目标价上调3%至12%，意愿下调4至12分；不自动修改报价或成交。");
  if(type==1)return new MarketEvent("AGENT_SURCHARGE",new BigDecimal("1.00"),BigDecimal.valueOf(1+random.nextInt(3),2),
    0,seed,"模拟经纪人要求：建议附加费为规则估值的1%至3%；须用户明确写入合同后才参与结算。");
  return new MarketEvent("WILLINGNESS_CHANGE",new BigDecimal("1.00"),new BigDecimal("0.00"),
    random.nextInt(21)-10,seed,"模拟谈判态度变化：意愿调整范围为-10至10分；不改变已签合同和球员归属。");
 }

 /** Versioned policy metadata for UI explanations and audit snapshots. */
 public static Map<String,Object> defaults(){
  Map<String,Object> values=new LinkedHashMap<String,Object>();values.put("ruleVersion",RULE_VERSION);values.put("source",SOURCE);
  values.put("maxClubRounds",MAX_CLUB_ROUNDS);values.put("maxContractRounds",MAX_CONTRACT_ROUNDS);values.put("maxExchangePlayers",MAX_EXCHANGE_PLAYERS);values.put("maxInstallments",MAX_INSTALLMENTS);
  values.put("installmentDiscountRate",DISCOUNT_RATE);values.put("defaultBudget",DEFAULT_BUDGET);
  values.put("expectedSalaryRate",SALARY_RATE);Map<String,Object> roleFactors=new LinkedHashMap<String,Object>();for(String role:new String[]{"CORE","STARTER","ROTATION","BENCH"})roleFactors.put(role,playerInterest(BigDecimal.ONE,new BigDecimal("100"),role,null).factors.get("roleFactor"));values.put("contractRoleSalaryFactors",roleFactors);values.put("currency","GBP");
  values.put("automaticPayments",false);values.put("automaticOwnershipChanges",false);
  return Collections.unmodifiableMap(values);
 }

 private static boolean positive(BigDecimal value){return value!=null&&value.signum()>0;}
 private static void nonnegative(BigDecimal value,String field){if(value!=null&&value.signum()<0)throw invalid(field+"不能为负数");}
 private static int bounded(BigDecimal value){return value.max(BigDecimal.ZERO).min(new BigDecimal("100")).setScale(0,RoundingMode.HALF_UP).intValue();}
 private static DomainException invalid(String message){return new DomainException("INVALID_INPUT",message);}
}
