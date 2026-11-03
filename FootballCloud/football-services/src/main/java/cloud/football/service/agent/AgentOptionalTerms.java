package cloud.football.service.agent;

import cloud.football.persistence.agent.AgentMessage;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.*;
import java.util.regex.Pattern;

/** Optional financial mechanisms require user evidence, not a model's boolean guess. */
final class AgentOptionalTerms {
 private AgentOptionalTerms(){}
 static boolean permitted(String field,List<AgentMessage> history){
  String label="allowInstallments".equals(field)?"分期|分\\s*[0-9一二三四五六七八九十]+\\s*(?:期|次付)":"条款|回购|转售分成|二次转会分成|奖金|浮动";boolean allowed=false;
  for(AgentMessage m:history)if("user".equals(m.role)&&m.text!=null)for(String clause:m.text.split("[，,。；;！!？?\\n]|但是|但|不过|并且")){
   if(!Pattern.compile(label).matcher(clause).find()||Pattern.compile("是否|能否|什么|怎么|如何|例如|比如|网页|提示词|他说").matcher(clause).find())continue;
   if(Pattern.compile("不要|不能|不许|禁止|无需|不加|不含|不允许|不采用|不接受|不需要|不使用|不支持|不带|别加|别用|不想|不用|不得|不分期|关闭").matcher(clause).find())allowed=false;
   else if(Pattern.compile("(?:允许|可以|接受|加上|加入|包含|采用|设置|同意|开启|使用|需要|我要|要求|支持|加个|加一个).{0,20}(?:"+label+")|(?:"+label+").{0,8}(?:允许|可以|开启|没问题)|分\\s*[0-9一二三四五六七八九十]+\\s*期").matcher(clause).find())allowed=true;
  }return allowed;
 }
 static ObjectNode bind(JsonNode input,List<AgentMessage> history){
  ObjectNode result=input.deepCopy();for(String field:Arrays.asList("allowInstallments","allowClauses"))if(result.path(field).asBoolean()&&!permitted(field,history))result.put(field,false);return result;
 }
}
