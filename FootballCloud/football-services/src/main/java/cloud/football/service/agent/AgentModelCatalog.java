package cloud.football.service.agent;

import cloud.football.persistence.agent.AgentSettings;
import cloud.football.domain.DomainException;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.*;
import java.net.URLEncoder;

/** Read-only catalog for the explicitly selected provider; never probes other origins. */
final class AgentModelCatalog {
 static Object load(AgentSettings s,AgentHttp http){
  String key=AgentSecrets.decrypt(s.encryptedKey,AgentProviders.scope(s));Map<String,String> headers=new LinkedHashMap<>();
  if("ANTHROPIC".equals(s.provider)){headers.put("x-api-key",key);headers.put("anthropic-version","2023-06-01");}
  else if("GEMINI".equals(s.provider))headers.put("x-goog-api-key",key);else headers.put("Authorization","Bearer "+key);
  Map<String,Map<String,Object>> found=new TreeMap<>();Set<String> seen=new HashSet<>();String cursor="";boolean more=false;long started=System.nanoTime();
  for(int page=0;page<8;page++){
   String suffix=cursor.isEmpty()?"":"?"+("GEMINI".equals(s.provider)?"pageToken=":"after_id=")+encode(cursor);
   JsonNode response=AgentSafety.redact(http.get(s.baseUrl+"/models"+suffix,headers),key);
   for(Map<String,Object> item:items(s.provider,response))found.put((String)item.get("id"),item);
   cursor="GEMINI".equals(s.provider)?response.path("nextPageToken").asText():"ANTHROPIC".equals(s.provider)&&response.path("has_more").asBoolean()?response.path("last_id").asText():"";
   more=!cursor.isEmpty();if(!more)break;if(cursor.length()>2048||!seen.add(cursor))throw new DomainException("AGENT_MODELS_INVALID","模型列表分页异常，请手动填写模型名称");
   if(found.size()>=2000||System.nanoTime()-started>30000000000L)break;
  }
  return Json.map("items",new ArrayList<>(found.values()),"partial",more,"provider",s.provider,"notice","供应商返回的模型目录；请测试连接，并通过实际训练对话确认工具支持。");
 }
 static List<Map<String,Object>> items(String provider,JsonNode body){
  boolean gemini="GEMINI".equals(provider);JsonNode values=body.path(gemini?"models":"data");if(!values.isArray())throw new DomainException("AGENT_MODELS_INVALID","供应商未提供可识别的模型列表，请手动填写模型名称");
  List<Map<String,Object>> out=new ArrayList<>();for(JsonNode row:values){
   if(gemini){boolean generate=false;for(JsonNode method:row.path("supportedGenerationMethods"))if("generateContent".equals(method.asText()))generate=true;if(!generate)continue;}
   String id=row.path(gemini?"name":"id").asText();if(gemini&&id.startsWith("models/"))id=id.substring(7);
   if(id.length()>160||!id.matches("[A-Za-z0-9_./:-]+")||gemini&&id.contains("/"))continue;
   String label=row.path(gemini?"displayName":"display_name").asText(id);if(label.length()>160)label=id;out.add(Json.map("id",id,"label",label));
  }return out;
 }
 private static String encode(String value){try{return URLEncoder.encode(value,"UTF-8");}catch(Exception e){throw new IllegalArgumentException();}}
}
