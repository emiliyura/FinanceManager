package org.example.storage;

import org.example.model.Report;

/** Кодек для экспорта и импорта снимков кошелька. */
public interface ReportCodec {

    String format();

    String serialize(Report report);

    Report deserialize(String content);
}
