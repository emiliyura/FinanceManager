package org.example.model;

import java.math.BigDecimal;
import java.util.Objects;
import org.example.util.Money;

/** Категория доходов или расходов с необязательным бюджетом. */
public final class Category {

    private String name;
    private final TransactionType type;
    private BigDecimal budget;

    public Category(String name, TransactionType type, BigDecimal budget) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("название категории не может быть пустым");
        }
        this.name = name.trim();
        this.type = Objects.requireNonNull(type, "type");
        if (type == TransactionType.INCOME && budget != null) {
            throw new IllegalArgumentException("бюджет можно задать только для категории расходов");
        }
        this.budget = budget == null ? null : Money.normalize(budget);
    }

    public Category(String name, TransactionType type) {
        this(name, type, null);
    }

    public String name() {
        return name;
    }

    public void setName(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("название категории не может быть пустым");
        }
        this.name = name.trim();
    }

    public TransactionType type() {
        return type;
    }

    /** Бюджет расходов; {@code null}, если лимит не задан. */
    public BigDecimal budget() {
        return budget;
    }

    public boolean hasBudget() {
        return budget != null;
    }

    public void setBudget(BigDecimal budget) {
        if (type == TransactionType.INCOME && budget != null) {
            throw new IllegalArgumentException("бюджет можно задать только для категории расходов");
        }
        this.budget = budget == null ? null : Money.normalize(budget);
    }

    public Category copy() {
        return new Category(name, type, budget);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof Category category)) {
            return false;
        }
        return name.equals(category.name)
                && type == category.type
                && Objects.equals(budget, category.budget);
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, type, budget);
    }

    @Override
    public String toString() {
        return name + " (" + type.displayName() + ")";
    }
}
