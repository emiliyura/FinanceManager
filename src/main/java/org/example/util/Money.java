package org.example.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Утилиты для работы с денежными суммами. */
public final class Money {

    public static final int SCALE = 2;

    private Money() {
    }

    public static BigDecimal zero() {
        return BigDecimal.ZERO.setScale(SCALE, RoundingMode.UNNECESSARY);
    }

    /**
     * Разбирает пользовательский ввод и приводит сумму к двум знакам после запятой.
     *
     * @throws IllegalArgumentException если значение пустое, отрицательное или имеет
     *                                  больше двух знаков после запятой
     */
    public static BigDecimal parse(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("сумма не указана");
        }
        String normalized = raw.trim().replace(',', '.');
        final BigDecimal value;
        try {
            value = new BigDecimal(normalized);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("некорректная сумма: " + raw, e);
        }
        if (value.signum() < 0) {
            throw new IllegalArgumentException("сумма не может быть отрицательной: " + raw);
        }
        if (value.signum() == 0) {
            throw new IllegalArgumentException("сумма должна быть больше нуля");
        }
        if (value.scale() > SCALE) {
            throw new IllegalArgumentException("слишком много знаков после запятой: " + raw);
        }
        return value.setScale(SCALE, RoundingMode.UNNECESSARY);
    }

    public static BigDecimal normalize(BigDecimal value) {
        if (value == null) {
            return null;
        }
        return value.setScale(SCALE, RoundingMode.HALF_UP);
    }

    public static String format(BigDecimal value) {
        return normalize(value).toPlainString();
    }
}
