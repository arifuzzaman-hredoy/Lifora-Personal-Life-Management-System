package com.lifora.api.finance;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public class FinanceDtos {
    public record CategoryAmount(Long categoryId, String categoryName, BigDecimal amount, double percent) {}
    public record BudgetStatus(Budget budget, String categoryName, BigDecimal spent, BigDecimal remaining, double percentUsed, boolean overBudget) {}
    public record MonthPoint(String month, BigDecimal income, BigDecimal expense, BigDecimal net) {}
    public record FinanceSummary(String month, String currency, BigDecimal income, BigDecimal expense, BigDecimal net,
                                 double savingsRate, int transactionCount, List<CategoryAmount> topExpenseCategories,
                                 List<BudgetStatus> budgets, List<Transaction> recentTransactions,
                                 List<MonthPoint> monthlyTrend, BigDecimal savingsTotal, BigDecimal savingsTarget) {}
    public record FinanceReport(LocalDate from, LocalDate to, String currency, BigDecimal income, BigDecimal expense,
                                BigDecimal net, int transactionCount, BigDecimal dailyAverageExpense,
                                List<CategoryAmount> expenseByCategory, List<CategoryAmount> incomeByCategory) {}
    public record ContributionRequest(@jakarta.validation.constraints.NotNull @jakarta.validation.constraints.DecimalMin("0.01") BigDecimal amount,
                                      LocalDate contributionDate, String note) {}
}
