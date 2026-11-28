package org.example.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.example.model.TransactionType;

/** Фильтр для подсчётов: тип операций, набор категорий и период. */
public final class StatsFilter {

    private TransactionType type;
    private final List<String> categories = new ArrayList<>();
    private LocalDate from;
    private LocalDate to;

    public StatsFilter type(TransactionType type) {
        this.type = type;
        return this;
    }

    public StatsFilter categories(List<String> categoryNames) {
        this.categories.clear();
        if (categoryNames != null) {
            categoryNames.stream()
                    .map(String::trim)
                    .filter(name -> !name.isEmpty())
                    .forEach(this.categories::add);
        }
        return this;
    }

    public StatsFilter from(LocalDate from) {
        this.from = from;
        return this;
    }

    public StatsFilter to(LocalDate to) {
        this.to = to;
        return this;
    }

    public TransactionType type() {
        return type;
    }

    public List<String> categories() {
        return List.copyOf(categories);
    }

    public LocalDate from() {
        return from;
    }

    public LocalDate to() {
        return to;
    }
}
