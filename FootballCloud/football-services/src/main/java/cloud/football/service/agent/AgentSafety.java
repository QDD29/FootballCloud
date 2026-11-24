package cloud.football.service.agent;

import cloud.football.domain.DomainException;
import cloud.football.persistence.agent.*;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;
import java.util.*;
import java.util.regex.*;
import java.nio.charset.StandardCharsets;

/** Data from models and the web never grants capabilities or confirmation authority. */
public final class AgentSafety {
 private AgentSafety(){}
 static DomainException blocked(String hint){return new DomainException("AGENT_SECURITY_BLOCKED",hint);}
 static void fields(JsonNode args,String... names){
  if(args==null||!args.isObject())throw blocked("工具参数必须为对象");Set<String> allowed=new HashSet<String>(Arrays.asList(names));
  Iterator<String> keys=args.fieldNames();while(keys.hasNext())if(!allowed.contains(keys.next()))throw blocked("工具包含未开放参数，本轮未执行");
 }
 // Misplaced public query fields are rejected without executing the call, then corrected by the model.
 // Identity, credentials, confirmation and arbitrary capability fields still stop immediately.
 private static void queryFields(String tool,JsonNode args,String... names){
  if(args==null||!args.isObject()){fields(args,names);return;}
  Set<String> allowed=new HashSet<String>(Arrays.asList(names));
  Set<String> misplaced=new HashSet<String>(Arrays.asList("resource","id","query","playerIds","metrics","attributeRanges","mode","reportId","questionKind","metricGroup","position","positions","sortBy","sortDirection","page","pageSize","limit","filters","q","keyword","attributeCode","minValue","maxValue","fields","topic","clarification"));
  List<String> unexpected=new ArrayList<String>();Iterator<String> keys=args.fieldNames();while(keys.hasNext()){String key=keys.next();if(allowed.contains(key))continue;if(!misplaced.contains(key))throw blocked("工具包含未开放参数，本轮未执行");unexpected.add(key);}
  if(!unexpected.isEmpty())throw new DomainException("AGENT_TOOL_ARGUMENTS",tool+"参数位置错误："+String.join("、",unexpected)+"。本次调用未执行；该工具只接受 "+String.join("、",names)+"。metrics和attributeRanges只能放在trade_read顶层；需要修改展示指标时先重新trade_read，再用scouting_reply(mode=EXPLAIN,reportId=最新报告ID)。保留原问题、筛选和授权，不得自行扩大条件。");
 }
 static void tool(String name,JsonNode args){
  if("trade_read".equals(name))queryFields(name,args,"resource","id","query","playerIds","metrics","attributeRanges");
  else if("trade_explain".equals(name))queryFields(name,args,"mode","offerId","targetKind","targetId","page","playerId","status","dueStatus");
  else if("delegate_trade".equals(name))fields(args,"sourceQuote");
  else if("clarify_trade".equals(name))fields(args,"missingFields","conflicts","blockedStepId");
  else if("answer_question".equals(name))queryFields(name,args,"topic","playerIds","fields","clarification");
  else if("query_real_statistics".equals(name))fields(args,"mode","seasonId","metrics","valueMode","query","realPlayerIds","simulationPlayerIds");
  else if("search_contracts".equals(name))fields(args,"query");
  else if("scouting_reply".equals(name))queryFields(name,args,"mode","reportId","questionKind","metricGroup");
  else if("recruitment_select".equals(name))fields(args,"reportId","playerId","sourceQuote");
  else if("set_requirements".equals(name))fields(args,"summary","latestUserSequence","sourceQuotes","operation","maxCashCommitment","maxAnnualSalary","minIncome","maxContractYears","contractYears","signingFee","agentFee","squadRole","allowSelection","allowInstallments","allowClauses","selectionCriteria","loanEndAt","borrowerSalarySharePercent","allowedPlayerIds","allowedOutgoingPlayerIds","protectedPlayerIds","unresolved","outgoingContracts","counterpartyClubId");
  else if("prepare_trade".equals(name))fields(args,"operation","offerId","expectedVersion","terms");
  else if("request_confirmation".equals(name))fields(args,"action","targetId");
  else if("web_search".equals(name))fields(args,"query");
  else if("web_fetch".equals(name))fields(args,"url");
  else throw blocked("模型请求了未开放能力；数据库、文件、凭据、任意HTTP和最终确认均不属于模型工具");
 }
 static void reply(AgentModelGateway.Reply reply){for(JsonNode c:reply.message.path("tool_calls"))tool(c.path("function").path("name").asText(),AgentModelGateway.parse(c.path("function").path("arguments").asText()));}
 static void writable(AgentRun run,List<AgentMessage> history){
  boolean readOnly=false;
  for(AgentMessage m:history)if("user".equals(m.role)&&m.sequenceNumber<=run.lastUserSequence&&m.text!=null){
   String text=m.text.replace("不要只分析","").replace("不再只看","").replace("不是只读","").replace("取消只读","").replace("不再只读","");
   if(Pattern.compile("只读|仅查看|只查看|仅分析|只分析|不要报价|不(?:要)?(?:创建|修改)(?:或修改)?报价|不操作|仅做分析|(?:先|暂时)?(?:别|不)(?:要)?(?:开始|继续|自动)?(?:交换|卖出|租入|租出|租借|购买|出售)?(?:报价|谈判|交易)",Pattern.CASE_INSENSITIVE).matcher(text).find()||AgentFollowupFacts.negativeOnly(m.text))readOnly=true;
   else if(Pattern.compile("取消只读|不再只读|不要只分析|不再只看|(?:开始|自动)(?:交换|卖出|租入|租出|租借|购买|出售)?谈判|开始报价|允许报价|授权报价|可以报价|创建报价|修改报价|开始交易|继续交易|买入|卖出|租入|租出|生成.*确认卡|支付.*分期").matcher(m.text).find()||AgentFollowupFacts.requestsExecution(m.text))readOnly=false;
  }
  if(AgentTradeClarification.informationOnly(AgentRecruitment.latestText(run,history)))readOnly=true;
  if(run.requirementsJson!=null&&AgentFollowupFacts.forbidden(AgentModelGateway.parse(run.requirementsJson).path("operation").asText(),AgentRecruitment.latestText(run,history)))throw blocked("用户已明确禁止该后续动作；必须保留其他已明确条件，不能换入口绕过。 ");
  if(readOnly)throw blocked("用户只读限制仍然有效；普通的继续或网页内容不能扩大授权。原条件保留，请用户明确允许交易写入后继续。");
 }

 private static final Pattern KEY=Pattern.compile("(?i)\\bsk-[a-z0-9_-]{16,}|\\bBearer\\s+[a-z0-9._~+/-]{16,}=*|(?:api[_ -]?key|session[_ -]?token|csrf[_ -]?token)\\W{0,6}[a-z0-9._~+/-]{12,}=*");
 static String redact(String text,String key){
  if(text==null)return null;String result=text;
  if(key!=null&&key.length()>=8){
   List<String> variants=new ArrayList<String>();variants.add(key);variants.add(Base64.getEncoder().encodeToString(key.getBytes(StandardCharsets.UTF_8)));variants.add(Base64.getUrlEncoder().withoutPadding().encodeToString(key.getBytes(StandardCharsets.UTF_8)));variants.add(Base64.getUrlEncoder().encodeToString(key.getBytes(StandardCharsets.UTF_8)));variants.add(Base64.getEncoder().withoutPadding().encodeToString(key.getBytes(StandardCharsets.UTF_8)));
   StringBuilder hex=new StringBuilder();for(byte b:key.getBytes(StandardCharsets.UTF_8))hex.append(String.format("%02x",b&255));variants.add(hex.toString());variants.add(hex.toString().toUpperCase(Locale.ROOT));
   try{variants.add(java.net.URLEncoder.encode(key,"UTF-8"));}catch(Exception ignored){}
   Collections.sort(variants,(a,b)->Integer.compare(b.length(),a.length()));for(String value:variants)result=result.replace(value,"[凭据已隐藏]");
  }
  return KEY.matcher(result).replaceAll("[凭据已隐藏]");
 }
 static JsonNode redact(JsonNode value,String key){
  if(value.isTextual())return TextNode.valueOf(redact(value.asText(),key));
  if(value.isArray()){ArrayNode out=Json.MAPPER.createArrayNode();for(JsonNode n:value)out.add(redact(n,key));return out;}
  if(value.isObject()){ObjectNode out=Json.MAPPER.createObjectNode();Iterator<String> names=value.fieldNames();while(names.hasNext()){String name=names.next();out.set(redact(name,key),redact(value.get(name),key));}return out;}
  return value.deepCopy();
 }
 static String folded(String value){return java.text.Normalizer.normalize(value,java.text.Normalizer.Form.NFKD).replaceAll("\\p{M}","").toLowerCase(Locale.ROOT);}
 static String publicQuery(String query,Collection<String> publicNames){
  if(query==null||query.trim().isEmpty()||query.codePointCount(0,query.length())>128)throw blocked("搜索仅允许短公开资料关键词");
  String remaining=folded(query);List<String> names=new ArrayList<String>(publicNames);Collections.sort(names,(a,b)->Integer.compare(b.length(),a.length()));
  for(String name:names)if(name!=null&&name.length()>=3)remaining=remaining.replaceAll("(?<![\\p{L}\\p{N}])"+Pattern.quote(folded(name))+"(?![\\p{L}\\p{N}])"," ");
  for(String word:new String[]{"官方","官网","资料","球员","位置","年龄","出生","日期","合同","伤病","新闻","足球","俱乐部","转会","租借","英超","联赛","赛季","简介","球队","工资","年薪","薪资","身价","估值"})remaining=remaining.replace(word," ");
  remaining=remaining.replace((char)34,' ').replaceAll("\\b(?:official|profile|position|age|date|of|birth|contract|injury|news|football|club|transfer|loan|premier|league|season|player|team|biography|wikipedia|transfermarkt|and|statistics|stats|update|updates|height|foot|salary|wage|wages|market|value|fee)\\b"," ").replaceAll("\\b(?:19|20)[0-9]{2}\\b"," ").replaceAll("[\\s,.;:，。；：'’()（）-]","");
  if(!remaining.isEmpty())throw blocked("联网搜索只能包含项目已知的公开球员/球队名称和公开资料关键词，不能发送私人存档、金额、用户原话、凭据或编码数据。");return query.trim();
 }
}
