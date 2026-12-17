package com.lifora.api.finance;

import com.lifora.api.common.ApiException;
import com.lifora.api.finance.FinanceDtos.*;
import com.lifora.api.user.PreferenceService;
import com.lifora.api.user.UserPreference;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class FinanceSummaryService {
    private final TransactionRepository transactionRepository;
    private final FinanceCategoryRepository categoryRepository;
    private final BudgetRepository budgetRepository;
    private final SavingsGoalRepository savingsRepository;
    private final PreferenceService preferenceService;

    private UserPreference pref(Long userId) {
        return preferenceService.getOrCreate(userId);
    }

    private ZoneId zone(UserPreference pref) {
        try {
            return ZoneId.of(pref.getTimezone());
        } catch (Exception e) {
            return ZoneId.of("Asia/Dhaka");
        }
    }

    private ZoneId zone(Long userId) {
        return zone(pref(userId));
    }

    private Map<Long, FinanceCategory> categories(Long userId) {
        return categoryRepository.findByUserId(userId).stream().collect(Collectors.toMap(FinanceCategory::getId, c -> c));
    }

    public FinanceReport report(Long userId, LocalDate from, LocalDate to) {
        if (to.isBefore(from)) throw ApiException.badRequest("'to' must be on or after 'from'");
        UserPreference pref = pref(userId);
        return reportFrom(transactionRepository.findByUserId(userId), categories(userId), pref.getCurrency(), from, to);
    }

    /** Builds a report from data already in memory, so multi-month summaries do not re-query per month. */
    private FinanceReport reportFrom(List<Transaction> all, Map<Long, FinanceCategory> categories, String currency, LocalDate from, LocalDate to) {
        List<Transaction> txs = all.stream()
                .filter(t -> t.getTransactionDate() != null && !t.getTransactionDate().isBefore(from) && !t.getTransactionDate().isAfter(to)).toList();
        BigDecimal income = txs.stream().filter(t -> "INCOME".equals(t.getType())).map(Transaction::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal expense = txs.stream().filter(t -> "EXPENSE".equals(t.getType())).map(Transaction::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        long days = from.until(to).getDays() + 1;
        BigDecimal avg = expense.divide(BigDecimal.valueOf(Math.max(1, days)), 2, RoundingMode.HALF_UP);
        return new FinanceReport(from, to, currency, income, expense, income.subtract(expense), txs.size(), avg,
                grouped(txs, categories, "EXPENSE"), grouped(txs, categories, "INCOME"));
    }

    private List<CategoryAmount> grouped(List<Transaction> txs, Map<Long, FinanceCategory> categories, String type) {
        BigDecimal total = txs.stream().filter(t -> type.equals(t.getType())).map(Transaction::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        Map<Long, BigDecimal> sums = new LinkedHashMap<>();
        for (Transaction t : txs) {
            if (!type.equals(t.getType())) continue;
            Long key = t.getCategoryId() == null ? -1L : t.getCategoryId();
            sums.merge(key, t.getAmount(), BigDecimal::add);
        }
        return sums.entrySet().stream()
                .map(e -> {
                    FinanceCategory c = categories.get(e.getKey());
                    double pct = total.signum() == 0 ? 0 : e.getValue().multiply(BigDecimal.valueOf(100)).divide(total, 1, RoundingMode.HALF_UP).doubleValue();
                    return new CategoryAmount(e.getKey() == -1L ? null : e.getKey(), c != null ? c.getName() : "Uncategorized", e.getValue(), pct);
                })
                .sorted(Comparator.comparing(CategoryAmount::amount).reversed()).toList();
    }

    public FinanceSummary summary(Long userId, String monthParam) {
        UserPreference pref = pref(userId);
        ZoneId zone = zone(pref);
        YearMonth month;
        try {
            month = monthParam != null && !monthParam.isBlank() ? YearMonth.parse(monthParam) : YearMonth.now(zone);
        } catch (Exception e) {
            throw ApiException.badRequest("month must be in YYYY-MM format");
        }
        LocalDate start = month.atDay(1);
        LocalDate end = month.atEndOfMonth();
        List<Transaction> all = transactionRepository.findByUserId(userId);
        Map<Long, FinanceCategory> categories = categories(userId);
        String currency = pref.getCurrency();
        FinanceReport base = reportFrom(all, categories, currency, start, end);
        double savingsRate = base.income().signum() == 0 ? 0 : base.income().subtract(base.expense()).multiply(BigDecimal.valueOf(100)).divide(base.income(), 1, RoundingMode.HALF_UP).doubleValue();
        List<Transaction> monthTxs = all.stream()
                .filter(t -> t.getTransactionDate() != null && !t.getTransactionDate().isBefore(start) && !t.getTransactionDate().isAfter(end)).toList();

        List<BudgetStatus> budgets = new ArrayList<>();
        for (Budget b : budgetRepository.findByUserId(userId).stream().filter(b -> month.toString().equals(b.getMonth())).toList()) {
            BigDecimal spent = monthTxs.stream().filter(t -> "EXPENSE".equals(t.getType()) && Objects.equals(t.getCategoryId(), b.getCategoryId()))
                    .map(Transaction::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal remaining = b.getLimitAmount().subtract(spent);
            double pct = b.getLimitAmount().signum() == 0 ? 0 : spent.multiply(BigDecimal.valueOf(100)).divide(b.getLimitAmount(), 1, RoundingMode.HALF_UP).doubleValue();
            FinanceCategory c = categories.get(b.getCategoryId());
            budgets.add(new BudgetStatus(b, c != null ? c.getName() : "Unknown", spent, remaining, pct, spent.compareTo(b.getLimitAmount()) > 0));
        }
        budgets.sort(Comparator.comparing(BudgetStatus::percentUsed).reversed());

        List<MonthPoint> trend = new ArrayList<>();
        for (int i = 5; i >= 0; i--) {
            YearMonth m = month.minusMonths(i);
            FinanceReport r = reportFrom(all, categories, currency, m.atDay(1), m.atEndOfMonth());
            trend.add(new MonthPoint(m.toString(), r.income(), r.expense(), r.net()));
        }
        List<Transaction> recent = monthTxs.stream()
                .sorted(Comparator.comparing(Transaction::getTransactionDate).reversed().thenComparing(Transaction::getId, Comparator.reverseOrder())).limit(8).toList();
        List<SavingsGoal> goals = savingsRepository.findByUserId(userId);
        BigDecimal savingsTotal = goals.stream().map(SavingsGoal::getCurrentAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal savingsTarget = goals.stream().map(SavingsGoal::getTargetAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new FinanceSummary(month.toString(), base.currency(), base.income(), base.expense(), base.net(), savingsRate,
                base.transactionCount(), base.expenseByCategory().stream().limit(6).toList(), budgets, recent,
                trend, savingsTotal, savingsTarget);
    }
}
