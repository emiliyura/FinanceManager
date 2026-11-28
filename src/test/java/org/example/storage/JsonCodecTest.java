package org.example.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class JsonCodecTest {

    @Test
    void roundTripsNestedStructuresAndNumbers() {
        Map<String, Object> source = new LinkedHashMap<>();
        source.put(" текст", "Зарплата \"январь\"\nстрока");
        source.put("сумма", new BigDecimal("2500.75"));
        source.put("флаг", true);
        source.put("пусто", null);
        source.put("список", List.of("Еда", new BigDecimal("300.00")));

        Object parsed = JsonCodec.parse(JsonCodec.stringify(source));
        Map<String, Object> result = JsonCodec.object(parsed);

        assertEquals("Зарплата \"январь\"\nстрока", JsonCodec.string(result.get(" текст")));
        assertEquals(new BigDecimal("2500.75"), JsonCodec.decimal(result.get("сумма")));
        assertEquals(true, result.get("флаг"));
        assertNull(result.get("пусто"));
        assertEquals(2, JsonCodec.array(result.get("список")).size());
    }

    @Test
    void parsesUnicodeEscapes() {
        Object parsed = JsonCodec.parse("\"\\u0415\\u0434\\u0430\"");
        assertEquals("Еда", JsonCodec.string(parsed));
    }

    @Test
    void rejectsMalformedJson() {
        assertThrows(IllegalArgumentException.class, () -> JsonCodec.parse("{\"a\": \"не закрыта"));
        assertThrows(IllegalArgumentException.class, () -> JsonCodec.parse("{} мусор"));
        assertThrows(IllegalArgumentException.class, () -> JsonCodec.parse("{a: 1}"));
    }

    @Test
    void decimalHelperAcceptsStringsAndRejectsGarbage() {
        assertEquals(new BigDecimal("10.50"), JsonCodec.decimal("10.50"));
        assertThrows(IllegalArgumentException.class, () -> JsonCodec.decimal("десять"));
        assertTrue(JsonCodec.array(null).isEmpty());
        assertTrue(JsonCodec.object(null).isEmpty());
    }
}
