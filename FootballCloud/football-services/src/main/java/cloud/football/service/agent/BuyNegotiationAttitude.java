package cloud.football.service.agent;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Arrays;

/** Presentation prompts only; financial rules stay in the existing policy. */
final class BuyNegotiationAttitude {
 static final String DEFAULT="FACTUAL";
 private BuyNegotiationAttitude(){}
 static String require(String value){if(!Arrays.asList("AGGRESSIVE","FRIENDLY","FACTUAL").contains(value))throw BuyNegotiationPolicy.bad("谈判态度须为咄咄逼人、平易近人或实事求是");return value;}
 static String current(JsonNode policy){return require(policy.path("attitude").asText(DEFAULT));}
 static String prompt(String value){
  String style="AGGRESSIVE".equals(require(value))?"咄咄逼人：措辞直接、强势，明确指出当前提案不足，主动要求让步；不辱骂、不威胁、不编造竞争买家。":"FRIENDLY".equals(value)?"平易近人：措辞友好、耐心，尊重对方并用合作语气解释分歧、提出建议。":"实事求是：措辞客观、简洁，围绕当前公开条件解释判断，避免情绪化或夸张。";
  return "\n本轮用户选择的谈判态度为"+style+"该态度仅影响explanation的语气与表达，不改变底线、decisionBounds、报价合法性、双方数据隔离或最终确认要求。每轮仍须针对当前提案重新生成理由，不照抄历史措辞。";
 }
}
