package cloud.football.service.simulation;

import cloud.football.domain.DomainException;
import cloud.football.domain.simulation.TransferRules;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/** Deterministic, GBP-only simulation rules. No real-world market value is inferred. */
public final class TradeMath {
 private TradeMath() { }
 public static final BigDecimal ZERO=new BigDecimal("0.00");
 public static final BigDecimal DEFAULT_BUDGET=TradeAiPolicy.DEFAULT_BUDGET;
 private static final int[] OVR={60,70,75,80,85,90,95};
 private static final long[] GBP={500000,3000000,8000000,20000000,50000000,110000000,200000000};

 public static BigDecimal amount(String text){return TransferRules.fee(text);}
 public static BigDecimal optional(JsonNode body,String name,BigDecimal fallback){
  if(!body.hasNonNull(name))return fallback;
  JsonNode value=body.get(name);
  if(!value.isTextual())throw invalid(name+"须为GBP金额文本");
  return amount(value.asText());
 }
 public static BigDecimal valuation(BigDecimal overall,BigDecimal potential){
  BigDecimal rating=overall==null?BigDecimal.valueOf(70):overall.max(BigDecimal.valueOf(60)).min(BigDecimal.valueOf(95));
  BigDecimal result=BigDecimal.valueOf(GBP[GBP.length-1]);
  for(int i=0;i<OVR.length-1;i++)if(rating.compareTo(BigDecimal.valueOf(OVR[i+1]))<=0){
   BigDecimal fraction=rating.subtract(BigDecimal.valueOf(OVR[i])).divide(BigDecimal.valueOf(OVR[i+1]-OVR[i]),8,RoundingMode.HALF_UP);
   result=BigDecimal.valueOf(GBP[i]).add(BigDecimal.valueOf(GBP[i+1]-GBP[i]).multiply(fraction));break;
  }
  if(potential!=null&&overall!=null&&potential.compareTo(overall)>0){
   int gap=Math.min(20,potential.subtract(overall).intValue());
   result=result.multiply(BigDecimal.ONE.add(BigDecimal.valueOf(gap).multiply(new BigDecimal("0.015"))));
  }
  return result.setScale(2,RoundingMode.HALF_UP);
 }
 public static final class Plan {
  public final BigDecimal upfront,future;
  public final List<BigDecimal> installments;
  private Plan(BigDecimal upfront,List<BigDecimal> installments){
   this.upfront=upfront;this.installments=installments;BigDecimal sum=ZERO;
   for(BigDecimal amount:installments)sum=sum.add(amount);this.future=sum;
  }
 }
 public static Plan plan(BigDecimal fee,JsonNode body){
  if(fee==null)throw invalid("固定交易费未设定");
  BigDecimal upfront=optional(body,"upfrontAmount",fee);
  List<BigDecimal> installments=new ArrayList<BigDecimal>();
  JsonNode nodes=body.get("installments");
  if(nodes!=null&&!nodes.isNull()){
   if(!nodes.isArray()||nodes.size()>TradeAiPolicy.MAX_INSTALLMENTS)throw invalid("未来分期只支持1至4期");
   for(JsonNode item:nodes){
    JsonNode amount=item.isObject()?item.get("amount"):item;
    if(amount==null||!amount.isTextual())throw invalid("分期金额须为GBP文本");
    BigDecimal parsed=TradeMath.amount(amount.asText());
    if(parsed.signum()==0)throw invalid("分期金额必须大于零");
    installments.add(parsed);
   }
  }
  Plan p=new Plan(upfront,installments);
  if(!p.upfront.add(p.future).equals(fee))throw invalid("首付加未来分期须等于固定交易费");
  if(installments.isEmpty()&&!upfront.equals(fee))throw invalid("没有分期时首付须等于固定交易费");
  return p;
 }
 public static BigDecimal available(BigDecimal cash,BigDecimal reserved){return cash.subtract(reserved);}
 public static void affordable(BigDecimal cash,BigDecimal reserved,BigDecimal immediate,BigDecimal future){
  if(cash==null||reserved==null||immediate==null||future==null||cash.signum()<0||reserved.signum()<0||immediate.signum()<0||future.signum()<0)throw invalid("财务金额无效");
  if(cash.subtract(reserved).compareTo(immediate.add(future))<0)
   throw new DomainException("INSUFFICIENT_BUDGET","可用预算不足，无法覆盖即时支出与未来固定义务");
 }
 public static String clubDecision(BigDecimal effective,BigDecimal target,int round){
  if(round<1||round>TradeAiPolicy.MAX_CLUB_ROUNDS)throw invalid("俱乐部谈判最多三轮");
  if(target==null||target.signum()<=0)throw invalid("卖方目标价格无效");
  BigDecimal ratio=effective.divide(target,6,RoundingMode.HALF_UP);
  if(ratio.compareTo(new BigDecimal("0.65"))<0)return "REJECTED";
  if(ratio.compareTo(new BigDecimal("0.85"))<0)return round==3?"REJECTED":"COUNTERED";
  if(ratio.compareTo(new BigDecimal("1.05"))<=0)return round>=2||ratio.compareTo(BigDecimal.ONE)>=0?"ACCEPTED":"COUNTERED";
  return "ACCEPTED";
 }
 public static String playerDecision(BigDecimal annualSalary,BigDecimal valuation,String role,int round){
  if(round<1||round>TradeAiPolicy.MAX_CONTRACT_ROUNDS)throw invalid("球员合同谈判最多两轮");
  if(annualSalary==null||annualSalary.signum()<0||valuation==null||valuation.signum()<=0)throw invalid("球员合同金额无效");
  BigDecimal target=contractTarget(valuation,role);
  if(annualSalary.compareTo(target)>=0)return "ACCEPTED";
  if(round==2||annualSalary.compareTo(target.multiply(new BigDecimal("0.65")))<0)return "REJECTED";
  return "COUNTERED";
 }
 public static BigDecimal contractTarget(BigDecimal valuation,String role){BigDecimal expected=valuation.multiply(TradeAiPolicy.SALARY_RATE).setScale(2,RoundingMode.HALF_UP);BigDecimal factor="CORE".equals(role)?new BigDecimal("0.85"):"STARTER".equals(role)?BigDecimal.ONE:"ROTATION".equals(role)?new BigDecimal("1.15"):new BigDecimal("1.30");return expected.multiply(factor).setScale(2,RoundingMode.CEILING);}
 private static DomainException invalid(String message){return new DomainException("INVALID_INPUT",message);}
}
