package org.example.storage;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.example.model.Category;
import org.example.model.Report;
import org.example.model.Transaction;
import org.example.model.TransactionType;
import org.example.util.Money;

/** Полный снимок состояния в JSON: категории, бюджеты и операции. */
public final class JsonReportCodec implements ReportCodec {

    private static final String REPORT_TYPE = "finance-report";

    @Override
    public String format() {
        return "json";
    }

    @Override
    public String serialize(Report report) {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("type", REPORT_TYPE);
        root.put("version", 1);
        root.put("owner", report.owner());
        root.put("generatedAt", report.generatedAt().toString());
        root.put("initialBalance", Money.format(report.initialBalance() == null
                ? Money.zero() : report.initialBalance()));
        root.put("categories", report.categories().stream().map(EntityJsonMapper::toMap).toList());
        root.put("transactions", report.transactions().stream().map(EntityJsonMapper::toMap).toList());
        return JsonCodec.stringify(root);
    }

    @Override
    public Report deserialize(String content) {
        Map<String, Object> root = JsonCodec.object(JsonCodec.parse(content));
        if (!REPORT_TYPE.equals(JsonCodec.string(root.get("type")))) {
            throw new IllegalArgumentException("это не отчёт FinanceManager");
        }
        String owner = JsonCodec.string(EntityJsonMapper.required(root, "owner"));
        LocalDateTime generatedAt = JsonCodec.dateTime(EntityJsonMapper.required(root, "generatedAt"));
        BigDecimal initialBalance = JsonCodec.decimal(EntityJsonMapper.required(root, "initialBalance"));
        List<Category> categories = new ArrayList<>();
        for (Object item : JsonCodec.array(root.get("categories"))) {
            Map<String, Object> map = JsonCodec.object(item);
            String name = EntityJsonMapper.requiredString(map, "name");
            TransactionType type = TransactionType.parse(EntityJsonMapper.requiredString(map, "type"));
            categories.add(new Category(name, type, JsonCodec.decimal(map.get("budget"))));
        }
        List<Transaction> transactions = new ArrayList<>();
        for (Object item : JsonCodec.array(root.get("transactions"))) {
            transactions.add(EntityJsonMapper.transactionFromMap(JsonCodec.object(item)));
        }
        return new Report(owner, generatedAt, initialBalance, categories, transactions);
    }
}
