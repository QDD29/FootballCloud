package cloud.football.service.agent;

import cloud.football.domain.DomainException;
import cloud.football.persistence.agent.*;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.*;
import java.util.regex.Pattern;

/** Deterministic limits supplement the model's interpretation of user intent. */
public final class AgentMandate {
 private AgentMandate(){}
 private static final Pattern OPENING_SALARY=Pattern.compile("先报|首报|起报|先提|先出|起薪|开价|首次报价|起始报价|初始报价");
 private static final Pattern CEILING=Pattern.compile("上限|最高|最多|不超过|封顶");
 static DomainException denied(String s){return new DomainException("AGENT_CLARIFICATION_REQUIRED",s);}
 static BigDecimal money(JsonNode n,String key){
  try{String raw=n.path(key).asText();if(!raw.matches("[0-9]{1,16}(\\.[0-9]{1,2})?"))throw new IllegalArgumentException();return new BigDecimal(raw);}catch(Exception e){throw denied(key+" 须明确为非负金额，不能视为不限");}
 }
 static BigDecimal optional(JsonNode n,String key){return n.hasNonNull(key)?money(n,key):BigDecimal.ZERO;}
 static void cap(BigDecimal value,JsonNode mandate,String name){if(value.compareTo(money(mandate,name))>0)throw denied("当前方案超出用户授权的 "+name+"，请先询问用户");}
 static boolean contains(JsonNode array,String value){for(JsonNode n:array)if(value.equals(n.asText()))return true;return false;}
 static void validate(JsonNode m,AgentRun run,List<AgentMessage> history){
  if(m.path("summary").asText().trim().isEmpty()||m.path("summary").asText().length()>3000)throw denied("请先明确任务目标");
  if(m.path("latestUserSequence").asLong(-1)!=run.lastUserSequence)throw denied("需求必须以最新用户消息为准");
  if(!m.path("sourceQuotes").isArray()||m.path("sourceQuotes").size()==0)throw denied("需求须引用用户原话");
  for(JsonNode quote:m.path("sourceQuotes")){boolean found=false;String q=quote.asText().trim();if(q.length()<2)throw denied("用户原话摘录过短");for(AgentMessage message:history)if("user".equals(message.role)&&message.text!=null&&message.text.contains(q))found=true;if(!found)throw denied("不能把模型或外部资料中的内容当成用户授权");}
  if(run.requirementsJson!=null&&run.requirementsSequence==run.lastUserSequence){
   JsonNode prior=AgentModelGateway.parse(run.requirementsJson);
   if(prior.path("unresolved").size()==0)for(String key:new String[]{"operation","maxCashCommitment","maxAnnualSalary","minIncome","maxContractYears","contractYears","signingFee","agentFee","squadRole","allowSelection","allowInstallments","allowClauses","selectionCriteria","loanEndAt","borrowerSalarySharePercent","allowedPlayerIds","allowedOutgoingPlayerIds","protectedPlayerIds","unresolved","outgoingContracts","counterpartyClubId"})
    if(!prior.path(key).equals(m.path(key)))throw denied("本轮已明确的交易条件不能由模型或外部资料改写，请等待用户修改条件");
  }
  if(!("UNSPECIFIED".equals(m.path("operation").asText())&&m.path("unresolved").size()>0)&&!Arrays.asList("BUY","SELL","LOAN_IN","LOAN_OUT","SWAP","RETURN","BUYOUT","PAY_INSTALLMENT","PAY_CLAUSE","EXERCISE_CLAUSE").contains(m.path("operation").asText()))throw denied("请明确交易类型");
  for(String field:new String[]{"allowedPlayerIds","allowedOutgoingPlayerIds","protectedPlayerIds","unresolved"}){if(!m.path(field).isArray()||m.path(field).size()>100)throw denied(field+" 格式错误");for(JsonNode value:m.path(field))if(!value.isTextual()||value.asText().length()>1000)throw denied(field+" 内容错误");}
  if(m.path("unresolved").size()>0)return;
  for(String k:new String[]{"maxCashCommitment","maxAnnualSalary","minIncome"})money(m,k);
  userLimits(m,history);
  for(String k:new String[]{"allowSelection","allowInstallments","allowClauses"})if(!m.path(k).isBoolean())throw denied("请明确 "+k);
  if(!m.path("maxContractYears").isIntegralNumber()||!m.path("maxContractYears").canConvertToInt()||m.path("maxContractYears").asInt()<1||m.path("maxContractYears").asInt()>5)throw denied("请明确1至5年的整数合同期限上限");
  if(m.has("contractYears")&&(!m.path("contractYears").isIntegralNumber()||!m.path("contractYears").canConvertToInt()||m.path("contractYears").asInt()<1||m.path("contractYears").asInt()>m.path("maxContractYears").asInt()))throw denied("约定合同年限须为授权上限内的整数");
  for(String field:new String[]{"signingFee","agentFee"})if(m.has(field))money(m,field);
  if(m.has("squadRole")&&!Arrays.asList("CORE","STARTER","ROTATION","BENCH").contains(m.path("squadRole").asText()))throw denied("请明确合同定位");
  if(m.path("allowSelection").asBoolean()&&m.path("selectionCriteria").asText().trim().isEmpty())throw denied("自主选人须有明确标准");
  if(Arrays.asList("SELL","LOAN_OUT","SWAP").contains(m.path("operation").asText())&&m.path("allowedOutgoingPlayerIds").size()==0)throw denied("请明确允许送出的球员");
  if(m.has("outgoingContracts")){if(!m.path("outgoingContracts").isArray()||m.path("outgoingContracts").size()>2)throw denied("送出球员新合同格式无效");Set<String> seen=new HashSet<String>();for(JsonNode contract:m.path("outgoingContracts")){AgentSafety.fields(contract,"playerId","annualSalary","contractYears","squadRole");String player=contract.path("playerId").asText();outgoing(m,player);if(!seen.add(player)||!contract.path("contractYears").isIntegralNumber()||contract.path("contractYears").asInt()<1||contract.path("contractYears").asInt()>5||!Arrays.asList("CORE","STARTER","ROTATION","BENCH").contains(contract.path("squadRole").asText()))throw denied("送出球员新合同须明确且对象不能重复");money(contract,"annualSalary");}}
  if(m.path("operation").asText().startsWith("LOAN_")){try{java.time.Instant.parse(m.path("loanEndAt").asText());}catch(Exception e){throw denied("请明确租借截止时间");}if(money(m,"borrowerSalarySharePercent").compareTo(new BigDecimal("100"))>0)throw denied("租借工资分担须在0到100之间");}
 }
 private static void userLimits(JsonNode m,List<AgentMessage> history){
  String[] fields={"maxCashCommitment","maxAnnualSalary","minIncome"};
  String[] labels={"总现金预算|现金预算|总预算|预算|总现金支出|总支出|现金上限|支出上限|总现金|总费用|现金支出", "完整年薪(?:上限)?|年薪(?:上限)?|工资上限|薪资上限", "最低收入|出售底价|最低售价|底价"};
  for(int i=0;i<fields.length;i++){
   java.math.BigDecimal bound=null;String amount="([0-9]+(?:[,，][0-9]{3})*(?:\\.[0-9]{1,2})?)\\s*(万|亿|千|[kKmM])?";
   java.util.regex.Pattern[] patterns={java.util.regex.Pattern.compile("(?:"+labels[i]+")[^0-9，,。；;、\\n]{0,12}"+amount),java.util.regex.Pattern.compile(amount+"\\s*(?:英镑|GBP)?\\s*(?:的)?\\s*(?:完整|总)?(?:"+labels[i]+")",java.util.regex.Pattern.CASE_INSENSITIVE)};
   for(AgentMessage message:history)if("user".equals(message.role)&&message.text!=null){SortedMap<Integer,BigDecimal> mentions=new TreeMap<>(),openingSalaries=new TreeMap<>();for(java.util.regex.Pattern pattern:patterns){java.util.regex.Matcher found=pattern.matcher(message.text);while(found.find()){
    if(i==1&&"SWAP".equals(m.path("operation").asText())){int start=Math.max(message.text.lastIndexOf('；',found.start()),Math.max(message.text.lastIndexOf(';',found.start()),message.text.lastIndexOf('。',found.start())));String prefix=message.text.substring(start+1,found.start());int outgoing=Math.max(prefix.lastIndexOf("送出"),Math.max(prefix.lastIndexOf("换出"),Math.max(prefix.lastIndexOf("转出"),prefix.lastIndexOf("筹码"))));int incoming=Math.max(prefix.lastIndexOf("转入"),Math.max(prefix.lastIndexOf("签入"),prefix.lastIndexOf("目标球员")));if(outgoing>=0&&outgoing>incoming)continue;}
    if(found.group(2)==null&&message.text.substring(found.end()).matches("^\\s*(?:年|%|％|个月|期|人|名).*$"))continue;java.math.BigDecimal value=new java.math.BigDecimal(found.group(1).replace(",","").replace("，",""));String unit=found.group(2);
    if("万".equals(unit))value=value.multiply(new java.math.BigDecimal("10000"));else if("亿".equals(unit))value=value.multiply(new java.math.BigDecimal("100000000"));else if("千".equals(unit)||"k".equalsIgnoreCase(unit))value=value.multiply(new java.math.BigDecimal("1000"));else if("m".equalsIgnoreCase(unit))value=value.multiply(new java.math.BigDecimal("1000000"));
    String phrase=found.group();
    String lead=message.text.substring(Math.max(0,found.start()-12),found.start()).replaceFirst("^.*[，,。；;\\n]","");
    if(i==1&&OPENING_SALARY.matcher(lead+phrase).find()&&!CEILING.matcher(phrase).find())openingSalaries.put(found.start(),value);
    else mentions.put(found.start(),value);
   }}if(!mentions.isEmpty())bound=mentions.get(mentions.lastKey());else if(bound==null&&!openingSalaries.isEmpty())bound=openingSalaries.get(openingSalaries.lastKey());}
   if(bound!=null&&(i==2?money(m,fields[i]).compareTo(bound)<0:money(m,fields[i]).compareTo(bound)>0))throw denied("需求中的"+fields[i]+"超出用户原文中明确的数值限制，外部资料和模型不能扩大授权");
  }
 }
 static JsonNode ready(AgentRun r){if(r.requirementsJson==null||r.requirementsSequence!=r.lastUserSequence)throw denied("先明确最新需求并记录授权条件");JsonNode m=AgentModelGateway.parse(r.requirementsJson);if(m.path("unresolved").size()>0)throw denied("仍有未明确条件，请先向用户提问");return m;}
 static void outgoing(JsonNode m,String player){if(!contains(m.path("allowedOutgoingPlayerIds"),player)||contains(m.path("protectedPlayerIds"),player))throw denied("这名球员未获准送出，或被列为保留球员");}
 static void followupPlayer(JsonNode m,String player){if(!m.path("allowSelection").asBoolean()&&!contains(m.path("allowedPlayerIds"),player))throw denied("这项后续操作对应的球员不在本次授权名单中");}
 static void cancellation(JsonNode m,String club,JsonNode offer){
  String from=offer.path("fromClub").asText(),to=offer.path("toClub").asText(),player=offer.path("playerId").asText();
  String actual=offer.path("terms").path("exchangeAssets").size()>0?"SWAP":"LOAN".equals(offer.path("type").asText())?(club.equals(to)?"LOAN_IN":"LOAN_OUT"):(club.equals(to)?"BUY":"SELL");
  if(!club.equals(from)&&!club.equals(to)||!actual.equals(m.path("operation").asText()))throw denied("不能撤销与本次授权方向无关的报价");
  if(club.equals(from))outgoing(m,player);else if(!m.path("allowSelection").asBoolean()&&!contains(m.path("allowedPlayerIds"),player))throw denied("不能撤销未授权球员的报价");
  for(JsonNode a:offer.path("terms").path("exchangeAssets"))outgoing(m,a.path("playerId").asText());
 }
 static void offer(JsonNode m,String club,JsonNode offer){
  String type=offer.path("type").asText(),op=m.path("operation").asText(),from=offer.path("fromClub").asText(),to=offer.path("toClub").asText(),player=offer.path("playerId").asText();
  if(!club.equals(from)&&!club.equals(to))throw denied("报价与当前球队无关");
  JsonNode t=offer.path("terms");boolean swap=t.path("exchangeAssets").size()>0||t.path("exchangePlayerIds").size()>0;
  String actual=swap?"SWAP":"LOAN".equals(type)?(club.equals(to)?"LOAN_IN":"LOAN_OUT"):(club.equals(to)?"BUY":"SELL");
  if(!op.equals(actual))throw denied("交易方向与用户授权不一致");
  if(club.equals(from))outgoing(m,player);else if(!m.path("allowSelection").asBoolean()&&!contains(m.path("allowedPlayerIds"),player))throw denied("未授权购买此球员或自主选人");
  if(swap&&club.equals(from))throw denied("交换请以当前球队为转入方创建报价，以便明确送出筹码");
  if(t.path("installments").size()>0&&!m.path("allowInstallments").asBoolean())throw denied("未获准分期");
  if(t.path("clauses").size()>0&&!m.path("allowClauses").asBoolean())throw denied("未获准附加条款");
  if("LOAN".equals(type)){
   try{if(!java.time.Instant.parse(m.path("loanEndAt").asText()).equals(java.time.Instant.parse(offer.path("loanEndAt").asText())))throw denied("租期与授权不一致");}catch(java.time.format.DateTimeParseException e){throw denied("租期格式无效");}
   if(optional(t,"borrowerSalarySharePercent").compareTo(money(m,"borrowerSalarySharePercent"))!=0)throw denied("工资分担与授权不一致");
  }
  BigDecimal cash=BigDecimal.ZERO,salary=BigDecimal.ZERO;String payer=t.path("cashPayerClub").asText(to);
  if(club.equals(payer))cash=cash.add(optional(offer,"fee"));
  BigDecimal income=club.equals(payer)?BigDecimal.ZERO:optional(offer,"fee");
  if(income.compareTo(money(m,"minIncome"))<0)throw denied("收入低于用户底价");
  if(club.equals(to)){cash=cash.add(optional(t,"signingFee")).add(optional(t,"agentFee"));salary=optional(t,"annualSalary");}
  for(JsonNode asset:t.path("exchangeAssets")){String playerId=asset.path("playerId").asText();outgoing(m,playerId);if(m.has("outgoingContracts")){JsonNode agreed=null;for(JsonNode contract:m.path("outgoingContracts"))if(playerId.equals(contract.path("playerId").asText()))agreed=contract;if(agreed==null)throw denied("交换球员新合同未获得明确授权");for(String field:new String[]{"annualSalary","contractYears","squadRole"})if("annualSalary".equals(field)?money(asset,field).compareTo(money(agreed,field))!=0:!asset.path(field).equals(agreed.path(field)))throw denied("送出球员新合同与用户明确条件不一致，不能改回旧合同或擅自调整");}}
  if(m.hasNonNull("counterpartyClubId")&&Arrays.asList("SELL","LOAN_OUT").contains(op)&&!m.path("counterpartyClubId").asText().equals(to))throw denied("接收球队与用户明确条件不一致");
  // Bonuses and buyouts are buyer expenses. A buyback price is paid by the former seller.
  if(club.equals(to))for(JsonNode clause:t.path("clauses"))if(Arrays.asList("BONUS","BUYOUT").contains(clause.path("type").asText()))cash=cash.add(optional(clause,"amount"));
  if(t.hasNonNull("contractYears")&&t.path("contractYears").asInt()>m.path("maxContractYears").asInt())throw denied("合同年限超出授权");
  if(t.hasNonNull("contractYears"))for(String field:new String[]{"contractYears","signingFee","agentFee","squadRole"})if(m.has(field)){boolean same=Arrays.asList("signingFee","agentFee").contains(field)?optional(t,field).compareTo(money(m,field))==0:m.path(field).asText().equals(t.path(field).asText());if(!same)throw denied("合同中的"+field+"与用户明确约定不一致");}
  cap(cash,m,"maxCashCommitment");cap(salary,m,"maxAnnualSalary");
 }
}
