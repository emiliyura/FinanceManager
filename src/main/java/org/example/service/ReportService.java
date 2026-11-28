package org.example.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.example.model.Report;
import org.example.storage.CsvReportCodec;
import org.example.storage.JsonReportCodec;
import org.example.storage.ReportCodec;
import org.example.util.FileWriterUtil;

/** Экспорт и импорт отчётов в поддерживаемых форматах. */
public final class ReportService {

    private final Map<String, ReportCodec> codecs = Stream.of(
                    new JsonReportCodec(), new CsvReportCodec())
            .collect(Collectors.toMap(ReportCodec::format, Function.identity()));

    public Set<String> formats() {
        return codecs.keySet();
    }

    public Path exportTo(Report report, String format, Path file) {
        ReportCodec codec = codec(format);
        FileWriterUtil.writeAtomic(file, codec.serialize(report));
        return file;
    }

    public Report importFrom(String format, Path file) {
        ReportCodec codec = codec(format);
        try {
            String content = Files.readString(file, StandardCharsets.UTF_8);
            if (!content.isEmpty() && content.charAt(0) == '\uFEFF') {
                content = content.substring(1);
            }
            return codec.deserialize(content);
        } catch (IOException exception) {
            throw new IllegalStateException("не удалось прочитать отчёт: " + file, exception);
        }
    }

    private ReportCodec codec(String format) {
        if (format == null) {
            throw new IllegalArgumentException("формат не указан. Доступные: " + formats());
        }
        ReportCodec codec = codecs.get(format.trim().toLowerCase(Locale.ROOT));
        if (codec == null) {
            throw new IllegalArgumentException("неизвестный формат: " + format
                    + ". Доступные: " + formats());
        }
        return codec;
    }
}
