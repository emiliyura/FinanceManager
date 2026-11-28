package org.example.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;
import org.example.util.Money;

/** Одна операция дохода или расхода в кошельке пользователя. */
public final class Transaction {

    private final long id;
    private final TransactionType type;
    private final String category;
    private final BigDecimal amount;
    private final String description;
    private final LocalDateTime timestamp;

    public Transaction(long id, TransactionType type, String category, BigDecimal amount,
                       String description, LocalDateTime timestamp) {
        if (category == null || category.isBlank()) {
            throw new IllegalArgumentException("категория операции не указана");
        }
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("сумма операции должна быть положительной");
        }
        this.id = id;
        this.type = Objects.requireNonNull(type, "type");
        this.category = category.trim();
        this.amount = Money.normalize(amount);
        this.description = description == null ? "" : description.trim();
        this.timestamp = Objects.requireNonNull(timestamp, "timestamp");
    }

    public long id() {
        return id;
    }

    public TransactionType type() {
        return type;
    }

    public String category() {
        return category;
    }

    public BigDecimal amount() {
        return amount;
    }

    public String description() {
        return description;
    }

    public LocalDateTime timestamp() {
        return timestamp;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof Transaction transaction)) {
            return false;
        }
        return id == transaction.id
                && type == transaction.type
                && category.equals(transaction.category)
                && amount.compareTo(transaction.amount) == 0
                && description.equals(transaction.description)
                && timestamp.equals(transaction.timestamp);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, type, category, amount.stripTrailingZeros(), description, timestamp);
    }
}
