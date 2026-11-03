package cloud.football.service.agent;

import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;
import java.math.*;
import java.util.*;
import java.util.regex.*;

/** Conversation facts are separate from executable proposals and private limits. */
final class BuyNegotiationDialogue {
 private BuyNegotiationDialogue(){}
 private static final Pattern BARE_MONEY=Pattern.compile("\\s*(?:£|GBP)?\\s*([0-9]{1,16}(?:\\.[0-9]{1,4})?)\\s*(万|亿)?\\s*(?:英镑|GBP)?\\s*",Pattern.CASE_INSENSITIVE);
 static ObjectNode bareProposal(String text,String stage){
  if(text==null)return null;Matcher m=BARE_MONEY.matcher(text);if(!m.matches())return null;
  BigDecimal value=new BigDecimal(m.group(1));if("万".equals(m.group(2)))value=value.multiply(new BigDecimal("10000"));if("亿".equals(m.group(2)))value=value.multiply(new BigDecimal("100000000"));
  if(value.scale()>2&&value.stripTrailingZeros().scale()>2)throw BuyNegotiationPolicy.bad("报价最多保留两位小数");
  return BuyNegotiationPolicy.obj(Json.map("CLUB".equals(stage)?"fee":"annualSalary",BuyNegotiationPolicy.amount(value)));
 }
 static ArrayNode recentUsers(JsonNode requests){
  ArrayNode result=Json.MAPPER.createArrayNode();for(int i=Math.max(0,requests.size()-8);i<requests.size();i++){JsonNode r=requests.path(i);if(!"SUPERSEDED".equals(r.path("status").asText()))result.addObject().put("text",r.path("text").asText()).put("stage",r.path("stage").asText()).put("status",r.path("status").asText());}return result;
 }
 static ObjectNode referenceQuestion(String latest,JsonNode recent,String stage){
  if(latest==null||latest.matches("(?s).*[0-9].*")||latest.matches("(?s).*[零〇一二两三四五六七八九十百千万亿]{2,}.*"))return null;
  String lower=latest.toLowerCase(Locale.ROOT);
  if(!lower.matches("(?s).*(?:这个|这笔|这个价|该金额|刚才|上一条|that|this|\\bit\\b).*"))return null;
  if(!lower.matches("(?s).*(?:吗|么|呢|能否|是否|能不能|可否|怎么样|如何|[?？]|\\bcan\\b|\\bcould\\b|\\bwould\\b|\\bhow\\b).*"))return null;
  if(lower.matches("(?s).*(?:改为|改成|换成|提交|就按|接受对方|同意对方|确认成交|\\bsubmit\\b|\\baccept\\b).*"))return null;
  for(int i=recent.size()-2;i>=0;i--){JsonNode r=recent.path(i);if(!stage.equals(r.path("stage").asText()))continue;ObjectNode value=bareProposal(r.path("text").asText(),stage);if(value!=null)return value;}
  return null;
 }
 static ArrayNode publicHistory(JsonNode dialogue){
  ArrayNode result=Json.MAPPER.createArrayNode();for(int i=Math.max(0,dialogue.size()-16);i<dialogue.size();i++){JsonNode d=dialogue.path(i);if(Arrays.asList("buyer","club","player").contains(d.path("role").asText())){ObjectNode publicEntry=Json.MAPPER.createObjectNode();for(String key:new String[]{"role","text","at"})if(d.has(key))publicEntry.set(key,d.get(key));result.add(publicEntry);}}return result;
 }
 static ArrayNode userHistory(JsonNode dialogue){ArrayNode result=Json.MAPPER.createArrayNode();for(int i=Math.max(0,dialogue.size()-24);i<dialogue.size();i++){JsonNode d=dialogue.path(i);if("human".equals(d.path("role").asText()))result.add(d);}return result;}
 static JsonNode counter(String stage,JsonNode stored,JsonNode policy,JsonNode offer,JsonNode limits){
  if(stored!=null&&stored.size()>0)return stored;
  String key="CLUB".equals(stage)?"lastPublicClubAskGBP":"lastPublicSalaryAskGBP";
  if("CLUB".equals(stage)&&"COUNTERED".equals(offer.path("status").asText())&&policy.has(key)){
   String price=BuyNegotiationPolicy.amount(BuyNegotiationPolicy.money(policy,key));return BuyNegotiationPolicy.obj(Json.map("fee",price,"upfrontAmount",price,"installments",Collections.emptyList()));
  }
  if("PLAYER".equals(stage)&&"ACCEPTED".equals(offer.path("status").asText())&&policy.has(key))return BuyNegotiationPolicy.contract(limits,BuyNegotiationPolicy.money(policy,key));
  return Json.MAPPER.createObjectNode();
 }
 static String money(BigDecimal value){return "£"+String.format(Locale.UK,"%,.2f",value);}
 static BigDecimal feeCap(JsonNode limits,BigDecimal available){return BuyNegotiationPolicy.money(limits,"maxCashCommitment").min(available).subtract(BuyNegotiationPolicy.money(limits,"signingFee")).subtract(BuyNegotiationPolicy.money(limits,"agentFee"));}
 static String pauseReason(String stage,JsonNode limits,JsonNode counter,JsonNode offer,BigDecimal available){
  boolean club="CLUB".equals(stage);BigDecimal cap=club?feeCap(limits,available):BuyNegotiationPolicy.money(limits,"maxAnnualSalary");String key=club?"fee":"annualSalary";
  if(club&&cap.signum()<=0)return "当前可用预算不足以覆盖约定费用与转会费，代谈已暂停；请核对资金或更换目标。未提交新报价，未成交。";
  JsonNode terms=club?offer:offer.path("terms");
  if(counter.has(key)&&terms.hasNonNull(key)&&BuyNegotiationPolicy.money(counter,key).compareTo(cap)>0&&BuyNegotiationPolicy.money(terms,key).compareTo(cap)>=0){
   BigDecimal ask=BuyNegotiationPolicy.money(counter,key);
   return "对方公开"+(club?"转会费":"年薪")+"报价为 "+money(ask)+"，高于当前可用"+(club?"转会费":"年薪")+"额度 "+money(cap)+"，差额 "+money(ask.subtract(cap))+"。我方报价已达此额度，代谈已暂停；你可以手动继续协商、核对授权条件或更换目标。未重复报价，未成交。";
  }return null;
 }
 static JsonNode questionTerms(JsonNode raw,String stage,JsonNode limits){
  if(raw==null||raw.size()==0)return Json.MAPPER.createObjectNode();String key="CLUB".equals(stage)?"fee":"annualSalary";BuyNegotiationPolicy.fields(raw,key);
  return BuyNegotiationPolicy.obj(Json.map(key,BuyNegotiationPolicy.amount(BuyNegotiationPolicy.money(raw,key))));
 }
 static ObjectNode reconfirmationProposal(JsonNode buyer,String stage,int rounds){
  JsonNode offer=buyer.path("offer");if(!"CLUB".equals(stage)||rounds==0||buyer.path("publicCounter").size()>0||!"DRAFT".equals(offer.path("status").asText())||offer.path("terms").path("installments").size()>0)return null;
  for(JsonNode instruction:buyer.path("privateUserInstructions"))if("PENDING".equals(instruction.path("status").asText()))return null;
  ObjectNode p=BuyNegotiationPolicy.obj(Json.map("fee",offer.path("fee").asText()));if(offer.path("terms").hasNonNull("upfrontAmount"))p.put("upfrontAmount",offer.path("terms").path("upfrontAmount").asText());return p;
 }
 static String answer(String stage,JsonNode question,JsonNode counter,JsonNode offer,String reason){
  boolean club="CLUB".equals(stage);String key=club?"fee":"annualSalary",label=club?"转会费":"完整年薪";
  StringBuilder reply=new StringBuilder();if(question!=null&&question.has(key))reply.append("你问的").append(label).append("是 ").append(money(BuyNegotiationPolicy.money(question,key))).append("。");
  if(counter.has(key))reply.append("我们目前的公开").append(label).append("要价为 ").append(money(BuyNegotiationPolicy.money(counter,key))).append("，尚未同意其他金额。");
  else {JsonNode terms=club?offer:offer.path("terms");if(terms.hasNonNull(key))reply.append("目前收到的正式").append(label).append("报价为 ").append(money(BuyNegotiationPolicy.money(terms,key))).append("，尚未取得本阶段同意。");}
  if("TERMS".equals(reason)||"ROLE".equals(reason)){JsonNode t=offer.path("terms");if(t.hasNonNull("contractYears"))reply.append("当前合同为 ").append(t.path("contractYears").asInt()).append(" 年，其他已约定条件保持不变。");}
  reply.append("这次询问没有修改正式报价，也没有接受或完成交易。");return reply.toString();
 }
 static String rejectedProposal(JsonNode raw,String stage,JsonNode limits,BigDecimal available,String fallback){
  boolean club="CLUB".equals(stage);String key=club?"fee":"annualSalary";
  if(raw!=null&&raw.has(key)){
   BigDecimal value=BuyNegotiationPolicy.money(raw,key),cap=club?feeCap(limits,available):BuyNegotiationPolicy.money(limits,"maxAnnualSalary");
   if(value.compareTo(cap)>0)return "这笔报价未发送给对方：你提出的"+(club?"转会费":"完整年薪")+" "+money(value)+" 超过当前可用"+(club?"转会费":"年薪")+"额度 "+money(cap.max(BigDecimal.ZERO))+"。"+(club?"本次总现金上限 "+money(BuyNegotiationPolicy.money(limits,"maxCashCommitment"))+"，账户可用预算 "+money(available)+"；分期不会减少总承诺。":"")+"原正式报价和对方反报价保留，请调整报价或先核对授权条件。";
  }return "这笔报价未发送给对方："+fallback+"。原条件与报价保留。";
 }
}
