package org.example.cli;

import java.util.ArrayList;
import java.util.List;

/** Простая таблица с выровненными колонками для вывода в терминал. */
public final class CliTable {

    private final List<String> headers;
    private final List<List<String>> rows = new ArrayList<>();

    public CliTable(String... headers) {
        this.headers = List.of(headers);
    }

    public void row(String... cells) {
        rows.add(List.of(cells));
    }

    public void print(ConsoleIO io) {
        int[] widths = new int[headers.size()];
        for (int i = 0; i < widths.length; i++) {
            widths[i] = Math.max(6, headers.get(i).length());
        }
        for (List<String> row : rows) {
            for (int i = 0; i < widths.length && i < row.size(); i++) {
                widths[i] = Math.max(widths[i], row.get(i).length());
            }
        }

        io.println("  " + format(headers, widths));
        int totalWidth = 0;
        for (int width : widths) {
            totalWidth += width;
        }
        totalWidth += 2 * (widths.length - 1);
        io.println("  " + "-".repeat(totalWidth));
        if (rows.isEmpty()) {
            io.println("  Нет данных");
            return;
        }
        for (List<String> row : rows) {
            io.println("  " + format(row, widths));
        }
    }

    private String format(List<String> cells, int[] widths) {
        StringBuilder line = new StringBuilder();
        for (int i = 0; i < widths.length; i++) {
            if (i > 0) {
                line.append("  ");
            }
            String value = i < cells.size() ? cells.get(i) : "";
            line.append(String.format("%-" + widths[i] + "s", value));
        }
        return line.toString().stripTrailing();
    }
}
