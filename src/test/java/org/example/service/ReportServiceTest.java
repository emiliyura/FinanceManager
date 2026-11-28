package org.example.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import org.example.model.Category;
import org.example.model.Report;
import org.example.model.Transaction;
import org.example.model.TransactionType;
import org.example.model.Wallet;
import org.example.support.InMemoryUserRepository;
import org.example.util.Money;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ReportServiceTest {

    @TempDir
    Path tempDir;

    private final ReportService reports = new ReportService();

    @Test
    void jsonReportKeepsBudgetsAndDescriptions() {
        Wallet wallet = sampleWallet();
        Report report = Report.from(wallet, Clock.fixed(Instant.parse("2026-01-15T12:00:00Z"),
                Clock.systemUTC().getZone()));

        String json = new org.example.storage.JsonReportCodec().serialize(report);
        Report restored = new org.example.storage.JsonReportCodec().deserialize(json);

        assertEquals("ivan", restored.owner());
        assertEquals(new BigDecimal("1000.00"), restored.initialBalance());
        assertEquals(2, restored.transactions().size());
        assertEquals(new BigDecimal("4000.00"), restored.categories().get(0).budget());
        assertEquals("обел; \"дома\"", restored.transactions().get(0).description());
    }

    @Test
    void csvReportRoundTripsTransactionsWithSeparators() {
        Report report = Report.from(sampleWallet(), Clock.systemUTC());
        String csv = new org.example.storage.CsvReportCodec().serialize(report);
        assertTrue(csv.contains("\"обел; \"\"дома\"\"\""));

        Report restored = new org.example.storage.CsvReportCodec().deserialize(csv);
        assertEquals(2, restored.transactions().size());
        assertEquals("обел; \"дома\"", restored.transactions().get(0).description());
        assertEquals(2, restored.categories().size());
    }

    @Test
    void exportAndImportThroughService() {
        Wallet wallet = sampleWallet();
        Path file = tempDir.resolve("nested/report.json");
        Report saved = Report.from(wallet, Clock.systemUTC());
        reports.exportTo(saved, "JSON", file);
        assertTrue(java.nio.file.Files.exists(file));

        Report loaded = reports.importFrom("json", file);
        assertEquals(2, loaded.transactions().size());
    }

    @Test
    void importedReportCanReplaceWalletData() {
        InMemoryUserRepository repository = new InMemoryUserRepository();
        AlertService alertService = new AlertService();
        FinanceService finance = new FinanceService(repository, new PasswordHasher(), alertService,
                Clock.systemUTC());
        finance.register("ivan", "secret");
        Report report = Report.from(sampleWallet(), Clock.systemUTC());

        finance.replaceWalletData("ivan", report.categories(), report.transactions(),
                report.initialBalance());

        assertEquals(new BigDecimal("1000.00"), finance.walletOf("ivan").initialBalance());
        assertEquals(2, finance.walletOf("ivan").transactions().size());
        assertEquals(new BigDecimal("4000.00"), finance.walletOf("ivan")
                .findCategory("Еда", TransactionType.EXPENSE).orElseThrow().budget());
    }

    @Test
    void brokenJsonReportIsRejectedWithClearMessage() {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> new org.example.storage.JsonReportCodec().deserialize("""
                        {"type":"finance-report","owner":"ivan",
                         "generatedAt":"2026-01-15T12:00:00","initialBalance":"0.00",
                         "categories":[],"transactions":[{"type":"INCOME"}]}
                        """));
        assertTrue(exception.getMessage().contains("отсутствует поле: id"));
    }

    @Test
    void csvImportKeepsCurrentInitialBalance() {
        InMemoryUserRepository repository = new InMemoryUserRepository();
        FinanceService finance = new FinanceService(repository, new PasswordHasher(),
                new AlertService(), Clock.systemUTC());
        finance.register("ivan", "secret");
        finance.walletOf("ivan").setInitialBalance(Money.parse("5000"));
        Report csvReport = new org.example.storage.CsvReportCodec()
                .deserialize(new org.example.storage.CsvReportCodec()
                        .serialize(Report.from(sampleWallet(), Clock.systemUTC())));

        finance.replaceWalletData("ivan", csvReport.categories(), csvReport.transactions(),
                csvReport.initialBalance());

        assertEquals(new BigDecimal("5000.00"), finance.walletOf("ivan").initialBalance());
    }

    @Test
    void rejectsUnknownFormatAndBrokenCsv() {
        assertEquals(2, reports.formats().size());
        assertThrows(IllegalArgumentException.class, () -> reports.importFrom("xml", tempDir.resolve("a")));
        assertThrows(IllegalArgumentException.class,
                () -> reports.exportTo(Report.from(sampleWallet(), Clock.systemUTC()),
                        "xml", tempDir.resolve("a.xml")));
        assertThrows(IllegalArgumentException.class,
                () -> new org.example.storage.CsvReportCodec().deserialize("a;b;c"));
    }

    private Wallet sampleWallet() {
        Wallet wallet = new Wallet("ivan");
        wallet.setInitialBalance(Money.parse("1000"));
        wallet.addCategory(new Category("Еда", TransactionType.EXPENSE, Money.parse("4000")));
        wallet.addCategory(new Category("Зарплата", TransactionType.INCOME));
        wallet.addTransaction(TransactionType.EXPENSE, "Еда", Money.parse("300.50"),
                "обел; \"дома\"", java.time.LocalDateTime.of(2026, 1, 15, 12, 0));
        wallet.addTransaction(TransactionType.INCOME, "Зарплата", Money.parse("20000"), "",
                java.time.LocalDateTime.of(2026, 1, 14, 10, 0));
        return wallet;
    }
}
