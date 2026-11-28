package org.example.storage;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Минимальный JSON-кодек без внешних зависимостей.
 * Поддерживает объекты, массивы, строки, числа, boolean и null.
 */
public final class JsonCodec {

    private JsonCodec() {
    }

    public static String stringify(Object value) {
        StringBuilder out = new StringBuilder();
        writeValue(value, out);
        return out.toString();
    }

    public static Object parse(String json) {
        if (json == null) {
            throw new IllegalArgumentException("JSON пуст");
        }
        Parser parser = new Parser(json);
        Object result = parser.readValue();
        parser.skipWhitespace();
        if (!parser.atEnd()) {
            throw parser.error("лишние символы после JSON");
        }
        return result;
    }

    public static Map<String, Object> object(Object value) {
        if (value == null) {
            return new LinkedHashMap<>();
        }
        if (!(value instanceof Map<?, ?> map)) {
            throw new IllegalArgumentException("ожидался JSON-объект");
        }
        Map<String, Object> result = new LinkedHashMap<>();
        map.forEach((key, item) -> result.put(String.valueOf(key), item));
        return result;
    }

    public static List<Object> array(Object value) {
        if (value == null) {
            return new ArrayList<>();
        }
        if (!(value instanceof List<?> list)) {
            throw new IllegalArgumentException("ожидался JSON-массив");
        }
        return new ArrayList<>(list);
    }

    public static String string(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    public static BigDecimal decimal(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return new BigDecimal(String.valueOf(value));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("некорректное число в JSON: " + value, e);
        }
    }

    public static LocalDateTime dateTime(Object value) {
        if (value == null) {
            return null;
        }
        return LocalDateTime.parse(String.valueOf(value));
    }

    private static void writeValue(Object value, StringBuilder out) {
        if (value == null) {
            out.append("null");
        } else if (value instanceof String text) {
            writeString(text, out);
        } else if (value instanceof Boolean || value instanceof Number) {
            out.append(value);
        } else if (value instanceof Enum<?> item) {
            writeString(item.name(), out);
        } else if (value instanceof LocalDateTime dateTime) {
            writeString(dateTime.toString(), out);
        } else if (value instanceof Map<?, ?> map) {
            out.append('{');
            boolean first = true;
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (!first) {
                    out.append(',');
                }
                first = false;
                writeString(String.valueOf(entry.getKey()), out);
                out.append(':');
                writeValue(entry.getValue(), out);
            }
            out.append('}');
        } else if (value instanceof Iterable<?> items) {
            out.append('[');
            boolean first = true;
            for (Object item : items) {
                if (!first) {
                    out.append(',');
                }
                first = false;
                writeValue(item, out);
            }
            out.append(']');
        } else {
            writeString(value.toString(), out);
        }
    }

    private static void writeString(String text, StringBuilder out) {
        out.append('"');
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\b' -> out.append("\\b");
                case '\f' -> out.append("\\f");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        out.append('"');
    }

    private static final class Parser {

        private final String source;
        private int position;

        private Parser(String source) {
            this.source = source;
        }

        private boolean atEnd() {
            return position >= source.length();
        }

        private void skipWhitespace() {
            while (!atEnd() && Character.isWhitespace(source.charAt(position))) {
                position++;
            }
        }

        private IllegalArgumentException error(String message) {
            return new IllegalArgumentException("Ошибка JSON на позиции " + position + ": " + message);
        }

        private char expect(char expected) {
            if (atEnd() || source.charAt(position) != expected) {
                throw error("ожидался символ '" + expected + "'");
            }
            return source.charAt(position++);
        }

        private Object readValue() {
            skipWhitespace();
            if (atEnd()) {
                throw error("неожиданный конец данных");
            }
            return switch (source.charAt(position)) {
                case '{' -> readObject();
                case '[' -> readArray();
                case '"' -> readString();
                case 't' -> readLiteral("true", Boolean.TRUE);
                case 'f' -> readLiteral("false", Boolean.FALSE);
                case 'n' -> readLiteral("null", null);
                default -> readNumber();
            };
        }

        private Map<String, Object> readObject() {
            expect('{');
            Map<String, Object> result = new LinkedHashMap<>();
            skipWhitespace();
            if (!atEnd() && source.charAt(position) == '}') {
                position++;
                return result;
            }
            while (true) {
                skipWhitespace();
                String key = readString();
                skipWhitespace();
                expect(':');
                result.put(key, readValue());
                skipWhitespace();
                if (!atEnd() && source.charAt(position) == ',') {
                    position++;
                    continue;
                }
                expect('}');
                return result;
            }
        }

        private List<Object> readArray() {
            expect('[');
            List<Object> result = new ArrayList<>();
            skipWhitespace();
            if (!atEnd() && source.charAt(position) == ']') {
                position++;
                return result;
            }
            while (true) {
                result.add(readValue());
                skipWhitespace();
                if (!atEnd() && source.charAt(position) == ',') {
                    position++;
                    continue;
                }
                expect(']');
                return result;
            }
        }

        private String readString() {
            expect('"');
            StringBuilder result = new StringBuilder();
            while (!atEnd()) {
                char c = source.charAt(position++);
                if (c == '"') {
                    return result.toString();
                }
                if (c != '\\') {
                    result.append(c);
                    continue;
                }
                if (atEnd()) {
                    throw error("незавершённый escape-символ");
                }
                char escaped = source.charAt(position++);
                switch (escaped) {
                    case '"', '\\', '/' -> result.append(escaped);
                    case 'b' -> result.append('\b');
                    case 'f' -> result.append('\f');
                    case 'n' -> result.append('\n');
                    case 'r' -> result.append('\r');
                    case 't' -> result.append('\t');
                    case 'u' -> {
                        if (position + 4 > source.length()) {
                            throw error("некорректный unicode-escape");
                        }
                        String hex = source.substring(position, position + 4);
                        position += 4;
                        try {
                            result.append((char) Integer.parseInt(hex, 16));
                        } catch (NumberFormatException e) {
                            throw error("некорректный unicode-escape: " + hex);
                        }
                    }
                    default -> throw error("неизвестный escape-символ: " + escaped);
                }
            }
            throw error("незакрытая строка");
        }

        private Object readLiteral(String literal, Object value) {
            if (!source.startsWith(literal, position)) {
                throw error("ожидалось " + literal);
            }
            position += literal.length();
            return value;
        }

        private BigDecimal readNumber() {
            int start = position;
            while (!atEnd() && "+-0123456789.eE".indexOf(source.charAt(position)) >= 0) {
                position++;
            }
            if (start == position) {
                throw error("ожидалось число");
            }
            try {
                return new BigDecimal(source.substring(start, position));
            } catch (NumberFormatException e) {
                throw error("некорректное число: " + source.substring(start, position));
            }
        }
    }
}
