package org.example.cli;

import java.util.ArrayList;
import java.util.List;

/** Разбор строки команды с поддержкой кавычек для аргументов с пробелами. */
public final class CommandLine {

    private CommandLine() {
    }

    public static List<String> parse(String line) {
        List<String> tokens = new ArrayList<>();
        if (line == null) {
            return tokens;
        }
        StringBuilder token = new StringBuilder();
        boolean quoted = false;
        boolean started = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '\\' && i + 1 < line.length() && (line.charAt(i + 1) == '"' || line.charAt(i + 1) == '\\')) {
                token.append(line.charAt(++i));
                started = true;
            } else if (c == '"') {
                quoted = !quoted;
                started = true;
            } else if (Character.isWhitespace(c) && !quoted) {
                if (started) {
                    tokens.add(token.toString());
                    token.setLength(0);
                    started = false;
                }
            } else {
                token.append(c);
                started = true;
            }
        }
        if (quoted) {
            throw new IllegalArgumentException("незакрытая кавычка в команде");
        }
        if (started) {
            tokens.add(token.toString());
        }
        return tokens;
    }
}
