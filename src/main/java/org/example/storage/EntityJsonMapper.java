package org.example.storage;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import org.example.model.Category;
import org.example.model.Transaction;
import org.example.model.TransactionType;
import org.example.util.Money;

/** Общее преобразование категорий и операций в JSON и обратно. */
public final class EntityJsonMapper {

    private EntityJsonMapper() {
    }

    public static Map<String, Object> toMap(Category category) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("name", category.name());
        map.put("type", category.type().name());
        map.put("budget", category.hasBudget() ? Money.format(category.budget()) : null);
        return map;
    }

    public static Category categoryFromMap(Map<String, Object> map) {
        String name = requiredString(map, "name");
        TransactionType type = TransactionType.parse(requiredString(map, "type"));
        BigDecimal budget = JsonCodec.decimal(map.get("budget"));
        return new Category(name, type, budget);
    }

    public static Map<String, Object> toMap(Transaction transaction) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", transaction.id());
        map.put("type", transaction.type().name());
        map.put("category", transaction.category());
        map.put("amount", Money.format(transaction.amount()));
        map.put("description", transaction.description());
        map.put("timestamp", transaction.timestamp().toString());
        return map;
    }

    public static Transaction transactionFromMap(Map<String, Object> map) {
        long id = JsonCodec.decimal(required(map, "id")).longValueExact();
        TransactionType type = TransactionType.parse(requiredString(map, "type"));
        String category = requiredString(map, "category");
        BigDecimal amount = JsonCodec.decimal(required(map, "amount"));
        String description = JsonCodec.string(map.get("description"));
        LocalDateTime timestamp = JsonCodec.dateTime(required(map, "timestamp"));
        return new Transaction(id, type, category, amount, description, timestamp);
    }

    public static Object required(Map<String, Object> map, String key) {
        if (!map.containsKey(key) || map.get(key) == null) {
            throw new IllegalArgumentException("в данных отсутствует поле: " + key);
        }
        return map.get(key);
    }

    public static String requiredString(Map<String, Object> map, String key) {
        String value = JsonCodec.string(required(map, key));
        if (value.isBlank()) {
            throw new IllegalArgumentException("пустое поле в данных: " + key);
        }
        return value;
    }
}
