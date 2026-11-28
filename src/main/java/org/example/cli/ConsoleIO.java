package org.example.cli;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;

/** Абстракция консоли: позволяет тестировать CLI с любыми потоками ввода/вывода. */
public final class ConsoleIO {

    private final BufferedReader reader;
    private final PrintWriter writer;

    public ConsoleIO(InputStream input, OutputStream output) {
        this(new InputStreamReader(input, StandardCharsets.UTF_8),
                new PrintWriter(new java.io.OutputStreamWriter(output, StandardCharsets.UTF_8), true));
    }

    public ConsoleIO(Reader reader, Writer writer) {
        this.reader = new BufferedReader(reader);
        this.writer = new PrintWriter(writer, true);
    }

    public String readLine(String prompt) {
        print(prompt);
        try {
            return reader.readLine();
        } catch (java.io.IOException exception) {
            throw new IllegalStateException("ошибка чтения команды", exception);
        }
    }

    public void print(String text) {
        writer.print(text);
        writer.flush();
    }

    public void println(String text) {
        writer.println(text);
        writer.flush();
    }

    public void error(String text) {
        println("[ОШИБКА] " + text);
    }

    public void alert(String text) {
        println(text);
    }
}
