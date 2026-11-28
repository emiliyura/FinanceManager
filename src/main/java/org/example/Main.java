package org.example;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import org.example.cli.Cli;
import org.example.cli.ConsoleIO;
import org.example.service.AlertService;
import org.example.service.FinanceService;
import org.example.service.PasswordHasher;
import org.example.service.ReportService;
import org.example.storage.JsonFileUserRepository;

/** Точка входа приложения: сборка слоёв и запуск консольного интерфейса. */
public final class Main {

    private Main() {
    }

    public static void main(String[] args) {
        Path dataFile = Path.of("data", "users.json");
        List<String> script = null;
        for (int i = 0; i < args.length; i++) {
            if ("--script".equals(args[i])) {
                if (++i >= args.length) {
                    System.err.println("После --script укажите файл с командами");
                    return;
                }
                try {
                    script = Files.readAllLines(Path.of(args[i]), StandardCharsets.UTF_8);
                } catch (IOException exception) {
                    System.err.println("Не удалось прочитать сценарий: " + exception.getMessage());
                    return;
                }
            } else {
                dataFile = Path.of(args[i]);
            }
        }

        JsonFileUserRepository repository = new JsonFileUserRepository(dataFile);
        AlertService alerts = new AlertService();
        FinanceService finance = new FinanceService(
                repository, new PasswordHasher(), alerts, Clock.systemDefaultZone());
        ReportService reports = new ReportService();
        ConsoleIO io = new ConsoleIO(System.in, System.out);

        if (repository.loadError() != null) {
            io.error(repository.loadError());
        }
        Cli cli = new Cli(finance, reports, io, alerts);
        if (script == null) {
            cli.run();
        } else {
            cli.executeScript(script);
        }
    }
}
