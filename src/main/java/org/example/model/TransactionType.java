package org.example.model;

/** Тип финансовой операции. */
public enum TransactionType {
    INCOME,
    EXPENSE;

    public String displayName() {
        return this == INCOME ? "доход" : "расход";
    }

    public static TransactionType parse(String raw) {
        if (raw == null) {
            throw new IllegalArgumentException("тип операции не указан");
        }
        return switch (raw.trim().toLowerCase(java.util.Locale.ROOT)) {
            case "income", "доход", "доходы", "+", "i" -> INCOME;
            case "expense", "расход", "расходы", "-", "e" -> EXPENSE;
            default -> throw new IllegalArgumentException("неизвестный тип операции: " + raw);
        };
    }
}
