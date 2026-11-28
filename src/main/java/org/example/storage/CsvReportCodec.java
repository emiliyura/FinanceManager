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

/** Журнал операций в CSV (разделитель — «;»). Бюджеты в CSV не сохраняются. */
public final class CsvReportCodec implements ReportCodec {

    private static final String HEADER = "type;category;amount;timestamp;description";

    @Override
    public String format() {
        return "csv";
    }

    @Override
    public String serialize(Report report) {
        StringBuilder out = new StringBuilder(HEADER).append('\n');
        for (Transaction transaction : report.transactions()) {
            out.append(escape(transaction.type().name())).append(';')
                    .append(escape(transaction.category())).append(';')
                    .append(Money.format(transaction.amount())).append(';')
                    .append(escape(transaction.timestamp().toString())).append(';')
                    .append(escape(transaction.description())).append('\n');
        }
        return out.toString();
    }

    @Override
    public Report deserialize(String content) {
        List<Transaction> transactions = new ArrayList<>();
        List<Category> categories = new ArrayList<>();
        Map<String, TransactionType> categoryTypes = new LinkedHashMap<>();
        String[] lines = content.split("\\R", -1);
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (line.isBlank()) {
                continue;
            }
            List<String> fields = parseLine(line);
            if (i == 0 && fields.get(0).equalsIgnoreCase("type")) {
                continue;
            }
            if (fields.size() != 5) {
                throw new IllegalArgumentException("строка " + (i + 1)
                        + ": ожидалось 5 полей, найдено " + fields.size());
            }
            TransactionType type;
            BigDecimal amount;
            LocalDateTime timestamp;
            try {
                type = TransactionType.parse(fields.get(0));
                amount = Money.parse(fields.get(2));
                timestamp = LocalDateTime.parse(fields.get(3));
            } catch (RuntimeException exception) {
                throw new IllegalArgumentException("строка " + (i + 1) + ": " + exception.getMessage(),
                        exception);
            }
            String category = fields.get(1);
            long id = transactions.size() + 1;
            transactions.add(new Transaction(id, type, category, amount, fields.get(4), timestamp));
            TransactionType previous = categoryTypes.putIfAbsent(
                    type.name() + ":" + category.toLowerCase(), type);
            if (previous == null) {
                categories.add(new Category(category, type));
            }
        }
        // CSV не хранит начальный баланс: null означает «оставить текущий».
        return new Report("imported", LocalDateTime.now(), null, categories, transactions);
    }

    private static String escape(String value) {
        if (value == null) {
            return "";
        }
        if (value.contains(";") || value.contains("\"") || value.contains("\n") || value.contains("\r")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }

    private static List<String> parseLine(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        field.append('"');
                        i++;
                    } else {
                        quoted = false;
                    }
                } else {
                    field.append(c);
                }
            } else if (c == '"') {
                quoted = true;
            } else if (c == ';') {
                fields.add(field.toString());
                field.setLength(0);
            } else {
                field.append(c);
            }
        }
        if (quoted) {
            throw new IllegalArgumentException("незакрытая кавычка в CSV: " + line);
        }
        fields.add(field.toString());
        return fields;
    }
}
