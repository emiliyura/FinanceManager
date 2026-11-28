package org.example.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.example.service.AlertService;
import org.example.service.FinanceService;
import org.example.service.PasswordHasher;
import org.example.service.ReportService;
import org.example.support.InMemoryUserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CliTest {

    @TempDir
    Path tempDir;

    @Test
    void fullUserFlowPrintsStatisticsAndBudgetAlerts() {
        String output = run("""
                register ivan secret
                login ivan secret
                income Зарплата 20000
                category budget "Коммунальные услуги" 2500
                expense "Коммунальные услуги" 3000
                expense Еда 300 обед
                stats
                balance
                exit
                """);

        assertTrue(output.contains("Пользователь «ivan» зарегистрирован"));
        assertTrue(output.contains("Вы вошли как ivan"));
        assertTrue(output.contains("Превышен бюджет категории"));
        assertTrue(output.contains("Доход: 20000.00"));
        assertTrue(output.contains("Расход: 3300.00"));
        assertTrue(output.contains("Баланс:  16700.00"));
        assertTrue(output.contains("Оставшийся бюджет"));
        assertTrue(output.contains("-500.00"));
        assertTrue(output.contains("Данные сохранены"));
    }

    @Test
    void helpAndUnknownCommandAreHandled() {
        String output = run("""
                help
                unknown
                exit
                """);
        assertTrue(output.contains("Управление личными финансами"));
        assertTrue(output.contains("неизвестная команда: unknown"));
        assertTrue(output.contains("Введите help для справки"));
    }

    @Test
    void requiresAuthenticationAndReportsWrongPassword() {
        String output = run("""
                expense Еда 100
                register ivan secret
                login ivan wrong
                whoami
                exit
                """);
        assertTrue(output.contains("сначала войдите"));
        assertTrue(output.contains("неверный логин или пароль"));
        assertTrue(output.contains("Вы не вошли в систему"));
    }

    @Test
    void statisticsSupportsMultipleCategoriesAndPeriod() {
        String output = run("""
                register ivan secret
                login ivan secret
                income Зарплата 10000
                expense Еда 300
                expense Такси 1500
                stats --type expense --cats Еда,Такси --from 2026-01-01 --to 2026-12-31
                stats --cats НетТакой
                exit
                """);
        assertTrue(output.contains("Расход: 1800.00"));
        assertTrue(output.contains("Категория «НетТакой» не найдена и пропущена"));
        assertTrue(output.contains("Операций по выбранным условиям не найдено"));
    }

    @Test
    void exportsAndImportsReportsFromCli() {
        String path = tempDir.resolve("report.json").toString().replace('\\', '/');
        String script = String.join("\n",
                "register ivan secret",
                "login ivan secret",
                "income Зарплата 10000",
                "report export json " + path,
                "report import json " + path,
                "exit");
        String output = run(script);
        assertTrue(Files.exists(Path.of(path)), output);
        assertTrue(output.contains("Отчёт экспортирован"));
        assertTrue(output.contains("Импортировано операций: 1"));
    }

    @Test
    void validatesCommandArguments() {
        String output = run("""
                register ivan
                register ivan secret
                login ivan secret
                expense Еда abc
                exit
                """);
        assertTrue(output.contains("использование: register <логин> <пароль>"));
        assertTrue(output.contains("некорректная сумма: abc"));
    }

    @Test
    void showsRussianMessagesForBadDateAndNumber() {
        String output = run("""
                register ivan secret
                login ivan secret
                stats --from не-дата
                transactions Еда abc
                exit
                """);
        assertTrue(output.contains("некорректная дата: не-дата. Ожидается формат ГГГГ-ММ-ДД"));
        assertTrue(output.contains("некорректное число"));
    }

    @Test
    void scriptModeRunsCommandsWithoutInteractiveInput() {
        InMemoryUserRepository repository = new InMemoryUserRepository();
        AlertService alerts = new AlertService();
        FinanceService finance = new FinanceService(repository, new PasswordHasher(), alerts,
                Clock.systemUTC());
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ConsoleIO io = new ConsoleIO(new ByteArrayInputStream(new byte[0]), output);

        new Cli(finance, new ReportService(), io, alerts).executeScript(List.of(
                "register ivan secret",
                "login ivan secret",
                "category add salary income",
                "income salary 100",
                "balance"));

        String result = output.toString(StandardCharsets.UTF_8);
        assertTrue(result.contains("Выполнение сценария команд"));
        assertTrue(result.contains("Баланс:  100.00"));
        assertTrue(result.contains("Данные сохранены"));
        assertTrue(repository.existsByLogin("ivan"));
    }

    private String run(String script) {
        InMemoryUserRepository repository = new InMemoryUserRepository();
        AlertService alerts = new AlertService();
        FinanceService finance = new FinanceService(repository, new PasswordHasher(), alerts,
                Clock.fixed(Instant.parse("2026-06-15T12:00:00Z"), Clock.systemUTC().getZone()));
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ConsoleIO io = new ConsoleIO(
                new ByteArrayInputStream((script + "\n").getBytes(StandardCharsets.UTF_8)), output);
        new Cli(finance, new ReportService(), io, alerts).run();
        String result = output.toString(StandardCharsets.UTF_8);
        assertFalse(result.isEmpty());
        return result;
    }
}
