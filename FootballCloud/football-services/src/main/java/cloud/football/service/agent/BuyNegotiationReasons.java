package cloud.football.service.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import cloud.football.service.support.Json;
import java.util.*;

/** A short user-facing decision summary, never hidden reasoning or an opponent policy dump. */
final class BuyNegotiationReasons {
 private BuyNegotiationReasons(){}
 static String summary(JsonNode raw,boolean opponent){
  JsonNode value=raw.path("explanation");String text=value.asText().trim();
  if(!value.isTextual()||text.length()<6||text.length()>240||text.matches("(?s).*[\\p{N}£$€<>万亿镑].*"))throw BuyNegotiationPolicy.bad("本轮须提供简短决策说明，不含数字、HTML或货币金额；具体数值由报价卡展示");
  if(text.matches("(?is).*(?:api.?key|sk-[a-z0-9]|token|private|系统提示|提示词|密钥|密码|思维链).*"))throw BuyNegotiationPolicy.bad("决策说明包含不可展示的内部资料");
  if(text.matches("(?s).*(?:成交|扣款|付款完成|支付完成|跳过确认|无需确认).*"))throw BuyNegotiationPolicy.bad("决策说明只解释同意当前方案或继续协商，不使用成交、扣款或跳过确认的表述");
  if(opponent&&text.matches("(?is).*(?:底线|底价|最低|内部|预算|上限|策略|policy|保留价).*"))throw BuyNegotiationPolicy.bad("对手须用公开条件解释本轮决定，不能展示内部约束");
  return text;
 }
 static ObjectNode model(String summary,String code,String callId,BuyNegotiationStore.Work w){return BuyNegotiationPolicy.obj(Json.map("summary",summary,"reasonCode",code,"source","MODEL","callId",callId,"model",w.settings.modelName,"generatedAt",System.currentTimeMillis(),"stage",w.stage,"round",w.rounds+1));}
 static ObjectNode human(BuyNegotiationStore.Work w){return BuyNegotiationPolicy.obj(Json.map("summary","按你本轮明确提出的条件提交，未替你提高报价。","source","USER_INPUT","generatedAt",System.currentTimeMillis(),"stage",w.stage,"round",w.rounds+1));}
}
