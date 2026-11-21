// 用途：汇总转会流水并组装资金账户响应。
package cloud.football.service.simulation;

import cloud.football.persistence.simulation.FinanceAccount;
import cloud.football.persistence.simulation.FinanceEntry;
import cloud.football.service.support.Json;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

final class TradeFinanceView {
    private TradeFinanceView() {}

    static Map<String, Object> account(FinanceAccount account) {
        return Json.map("clubId", account.clubId, "cashBalance", account.cashBalance.toPlainString(),
            "initialBalance", account.initialBalance.toPlainString(),
            "reservedObligations", account.reservedObligations.toPlainString(),
            "availableBudget", TradeMath.available(account.cashBalance, account.reservedObligations).toPlainString(),
            "firstSettlementAt", account.firstSettlementAt, "version", account.version, "currency", "GBP",
            "source", "SIMULATED", "budgetOrigin", account.budgetOrigin);
    }

    static final class SettledCashFlow {
        final BigDecimal income;
        final BigDecimal expenses;

        SettledCashFlow(List<FinanceEntry> entries) {
            BigDecimal earned = TradeMath.ZERO;
            BigDecimal spent = TradeMath.ZERO;
            for (FinanceEntry entry : entries) {
                if (entry.transferId == null || entry.amount == null) {
                    continue;
                }
                if (entry.amount.signum() > 0) {
                    earned = earned.add(entry.amount);
                } else {
                    spent = spent.subtract(entry.amount);
                }
            }
            income = earned;
            expenses = spent;
        }
    }

    static Map<String, Object> summary(String club, FinanceAccount account, boolean canEditInitialBudget,
                                      BigDecimal salary, List<FinanceEntry> entries, SettledCashFlow cashFlow) {
        return Json.map("initialized", account != null, "canEditInitialBudget", canEditInitialBudget,
            "clubId", club, "cashBalance", account == null ? TradeMath.ZERO.toPlainString() : account.cashBalance.toPlainString(),
            "initialBalance", account == null ? null : account.initialBalance.toPlainString(),
            "reservedObligations", account == null ? TradeMath.ZERO.toPlainString() : account.reservedObligations.toPlainString(),
            "availableBudget", account == null ? TradeMath.ZERO.toPlainString()
                : TradeMath.available(account.cashBalance, account.reservedObligations).toPlainString(),
            "suggestedInitialBudget", TradeMath.DEFAULT_BUDGET.toPlainString(), "suggestionSource", "SIMULATED_DEFAULT",
            "annualSalaryCommitment", salary.toPlainString(), "version", account == null ? null : account.version,
            "budgetOrigin", account == null ? null : account.budgetOrigin, "currency", "GBP", "entries", entries,
            "settledIncome", cashFlow.income.toPlainString(), "settledExpenses", cashFlow.expenses.toPlainString(),
            "netCashFlow", cashFlow.income.subtract(cashFlow.expenses).toPlainString());
    }
}
