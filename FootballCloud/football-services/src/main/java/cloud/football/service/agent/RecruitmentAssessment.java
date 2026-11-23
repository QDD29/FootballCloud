package cloud.football.service.agent;

import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.math.BigDecimal;

/** Coach-facing estimates use public valuation and terms, never the opponent's reservation price. */
final class RecruitmentAssessment {
    private RecruitmentAssessment() {}

    private static BigDecimal amount(JsonNode value) {
        if (!value.isTextual() && !value.isNumber()) return null;
        try {
            BigDecimal n=new BigDecimal(value.asText());
            return n.signum()<0 ? null : n;
        } catch (NumberFormatException invalid) { return null; }
    }

    static ObjectNode evaluate(JsonNode view, JsonNode reference) {
        ObjectNode report=Json.MAPPER.createObjectNode();
        JsonNode offer=view.path("offer"), terms=offer.path("terms"), limits=view.path("limits");
        BigDecimal valuation=amount(reference), fee=amount(offer.path("fee"));
        BigDecimal ask=amount(view.path("counter").path("fee"));
        BigDecimal cash=amount(limits.path("maxCashCommitment"));
        BigDecimal signing=amount(limits.path("signingFee")), agency=amount(limits.path("agentFee"));
        BigDecimal salary=amount(terms.path("annualSalary"));
        BigDecimal salaryCap=amount(limits.path("maxAnnualSalary"));
        report.put("currency","GBP").put("player",view.path("playerName").asText());
        report.put("status",view.path("status").asText());
        ObjectNode fees=report.putObject("fee_range");
        if (valuation!=null && cash!=null && signing!=null && agency!=null) {
            BigDecimal budget=cash.subtract(signing).subtract(agency).max(BigDecimal.ZERO);
            BigDecimal anchor=ask!=null ? ask : fee;
            fees.put("cashCeiling",budget).put("reference",valuation);
            if (anchor!=null) {
                BigDecimal low=valuation.min(anchor), high=valuation.max(anchor).min(budget);
                if (low.compareTo(high)<=0) fees.put("low",low).put("high",high);
                fees.put("basis",ask==null?"参考估值与当前提案，受授权现金额度约束":"参考估值与公开要价，受授权现金额度约束");
                if (low.compareTo(high)>0) fees.put("basis","报价依据与授权现金额度没有交集，建议复核预算");
            }
        }
        ObjectNode wages=report.putObject("wage_structure");
        if (salary!=null) wages.put("annualSalary",salary);
        if (salaryCap!=null) wages.put("annualLimit",salaryCap);
        if (salary!=null && salaryCap!=null) {
            wages.put("headroom",salaryCap.subtract(salary));
            wages.put("risk",salary.compareTo(salaryCap)>0?"年薪超出授权额度":
                salary.compareTo(salaryCap.multiply(new BigDecimal("0.90")))>=0?"年薪接近授权额度，需与队内同位置薪级复核":"年薪在授权额度内，签署前复核同位置薪级");
        } else wages.put("risk","合同年薪或授权额度待补，暂缓薪级判断");
        String role=terms.path("squadRole").asText(limits.path("squadRole").asText());
        String cycle="STARTER".equals(role)||"CORE".equals(role) ?
            "首周复核压迫触发与出球路线，第二周通过合练决定首发适配。" :
            "前两周随轮换组演练位置职责，第三周结合对抗录像复核出场安排。";
        report.put("integration_plan",cycle+"以上为复核节点，实际进度取决于合练表现。");
        return report;
    }
}
