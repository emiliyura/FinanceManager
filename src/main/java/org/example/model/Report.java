package org.example.model;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/** Снимок состояния кошелька для экспорта и импорта. */
public final class Report {

    private final String owner;
    private final LocalDateTime generatedAt;
    private final BigDecimal initialBalance;
    private final List<Category> categories;
    private final List<Transaction> transactions;

    public Report(String owner, LocalDateTime generatedAt, BigDecimal initialBalance,
                  List<Category> categories, List<Transaction> transactions) {
        this.owner = owner;
        this.generatedAt = generatedAt;
        this.initialBalance = initialBalance;
        this.categories = List.copyOf(categories);
        this.transactions = List.copyOf(transactions);
    }

    public static Report from(Wallet wallet, Clock clock) {
        return new Report(wallet.ownerLogin(), LocalDateTime.now(clock), wallet.initialBalance(),
                wallet.categories(), wallet.transactions());
    }

    public String owner() {
        return owner;
    }

    public LocalDateTime generatedAt() {
        return generatedAt;
    }

    public BigDecimal initialBalance() {
        return initialBalance;
    }

    public List<Category> categories() {
        return categories;
    }

    public List<Transaction> transactions() {
        return transactions;
    }
}
