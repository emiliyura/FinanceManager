package org.example.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.example.util.Money;

/** Результат подсчётов по выбранным операциям. */
public final class Statistics {

    private BigDecimal income = Money.zero();
    private BigDecimal expense = Money.zero();
    private BigDecimal walletBalance = Money.zero();
    private final Map<String, BigDecimal> incomeByCategory = new LinkedHashMap<>();
    private final Map<String, BigDecimal> expenseByCategory = new LinkedHashMap<>();
    private final Map<String, BigDecimal> budgetsRemaining = new LinkedHashMap<>();
    private final List<String> warnings = new ArrayList<>();
    private int transactionCount;

    public void add(String category, BigDecimal amount, boolean income) {
        if (income) {
            this.income = Money.normalize(this.income.add(amount));
            incomeByCategory.merge(category, amount, BigDecimal::add);
        } else {
            this.expense = Money.normalize(this.expense.add(amount));
            expenseByCategory.merge(category, amount, BigDecimal::add);
        }
        transactionCount++;
    }

    public BigDecimal income() {
        return income;
    }

    public BigDecimal expense() {
        return expense;
    }

    public BigDecimal walletBalance() {
        return walletBalance;
    }

    public void walletBalance(BigDecimal walletBalance) {
        this.walletBalance = Money.normalize(walletBalance);
    }

    public Map<String, BigDecimal> incomeByCategory() {
        return Collections.unmodifiableMap(incomeByCategory);
    }

    public Map<String, BigDecimal> expenseByCategory() {
        return Collections.unmodifiableMap(expenseByCategory);
    }

    public Map<String, BigDecimal> budgetsRemaining() {
        return Collections.unmodifiableMap(budgetsRemaining);
    }

    public void budgetRemaining(String category, BigDecimal remaining) {
        budgetsRemaining.put(category, Money.normalize(remaining));
    }

    public List<String> warnings() {
        return List.copyOf(warnings);
    }

    public void warn(String message) {
        warnings.add(message);
    }

    public int transactionCount() {
        return transactionCount;
    }
}
