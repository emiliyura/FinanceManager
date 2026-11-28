package org.example.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.Test;

class CommandLineTest {

    @Test
    void splitsSimpleCommand() {
        assertEquals(List.of("expense", "Еда", "300"), CommandLine.parse("expense Еда 300"));
    }

    @Test
    void keepsQuotedArgumentsTogether() {
        assertEquals(List.of("expense", "Коммунальные услуги", "300", "обед дома"),
                CommandLine.parse("expense \"Коммунальные услуги\" 300 \"обед дома\""));
    }

    @Test
    void supportsEscapedQuotes() {
        assertEquals(List.of("report", "export", "json", "file \"1\".json"),
                CommandLine.parse("report export json \"file \\\"1\\\".json\""));
    }

    @Test
    void rejectsUnclosedQuote() {
        assertThrows(IllegalArgumentException.class, () -> CommandLine.parse("expense \"Еда"));
    }

    @Test
    void handlesEmptyInput() {
        assertEquals(List.of(), CommandLine.parse("   "));
    }
}
