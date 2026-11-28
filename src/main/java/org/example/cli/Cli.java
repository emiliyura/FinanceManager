package org.example.cli;

import java.math.BigDecimal;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.example.model.Category;
import org.example.model.Report;
import org.example.model.Transaction;
import org.example.model.TransactionType;
import org.example.model.User;
import org.example.model.Wallet;
import org.example.service.AlertService;
import org.example.service.FinanceService;
import org.example.service.ReportService;
import org.example.service.StatsFilter;
import org.example.service.Statistics;
import org.example.util.Money;

/** Терминальный интерфейс: цикл чтения команд и их обработка. */
public final class Cli {

    private static final String HELP = """
            ══ Управление личными финансами ══
            Регистрация и вход:
              register <логин> <пароль>       — создать пользователя и кошелёк
              login <логин> <пароль>          — войти (данные кошелька загружаются)
              logout                          — выйти из учётки
              whoami                          — текущий пользователь

            Операции:
              income <категория> <сумма> [комментарий]
              expense <категория> <сумма> [комментарий]
              transfer <логин> <сумма> [комментарий] — перевод другому пользователю
              balance                         — доходы, расходы и текущий баланс

            Категории и бюджеты:
              category list [income|expense]
              category add <имя> <income|expense> [бюджет]
              category rename <имя> <income|expense> <новое имя>
              category remove <имя> <income|expense>
              category budget <имя> <сумма|none>    — лимит расходов; none сбрасывает
              budget                              — все бюджеты и остатки

            Отчёты:
              stats [--type income|expense] [--cats Еда,Такси] [--from ГГГГ-ММ-ДД] [--to ГГГГ-ММ-ДД]
              transactions [категория] [лимит]     — последние операции
              report export <csv|json> <файл>
              report import <csv|json> <файл>     — заменить данные текущего кошелька

            Прочее:
              help                            — эта справка
              exit                            — выход с сохранением данных

            Пример:
              register ivan secret
              login ivan secret
              income Зарплата 20000
              category budget "Коммунальные услуги" 2500
              expense "Коммунальные услуги" 3000
              stats
            """;

    private final FinanceService finance;
    private final ReportService reports;
    private final ConsoleIO io;
    private String currentLogin;
    private boolean running = true;

    public Cli(FinanceService finance, ReportService reports, ConsoleIO io, AlertService alerts) {
        this.finance = finance;
        this.reports = reports;
        this.io = io;
        alerts.addListener(io::alert);
    }

    public void run() {
        io.println("Добро пожаловать! Введите help для списка команд.");
        while (running) {
            String line = io.readLine("finance> ");
            if (line == null) {
                shutdown();
                break;
            }
            handle(line);
        }
    }

    /** Выполняет команды из файла без интерактивного ввода (удобно для IDE/CI). */
    public void executeScript(List<String> lines) {
        io.println("Добро пожаловать! Выполнение сценария команд.");
        for (String line : lines) {
            if (!running || line == null || line.isBlank()) {
                continue;
            }
            io.print("finance> " + line + System.lineSeparator());
            handle(line);
        }
        shutdown();
    }

    private void handle(String line) {
        try {
            execute(line);
        } catch (DateTimeParseException exception) {
            io.error("некорректная дата: " + exception.getParsedString()
                    + ". Ожидается формат ГГГГ-ММ-ДД");
        } catch (NumberFormatException exception) {
            io.error("некорректное число: " + exception.getMessage());
        } catch (InvalidPathException exception) {
            io.error("некорректный путь к файлу: " + exception.getInput());
        } catch (IllegalArgumentException exception) {
            io.error(exception.getMessage());
        } catch (RuntimeException exception) {
            io.error("внутренняя ошибка: "
                    + (exception.getMessage() == null ? exception.getClass().getSimpleName()
                    : exception.getMessage()));
        }
    }

    public void execute(String line) {
        if (line == null || line.isBlank()) {
            return;
        }
        List<String> args = CommandLine.parse(line);
        String command = args.get(0).toLowerCase(Locale.ROOT);
        switch (command) {
            case "help", "?" -> io.print(HELP);
            case "exit", "quit" -> shutdown();
            case "register" -> register(args);
            case "login" -> login(args);
            case "logout" -> logout();
            case "whoami" -> io.println(currentLogin == null
                    ? "Вы не вошли в систему" : "Текущий пользователь: " + currentLogin);
            case "income" -> addOperation(args, TransactionType.INCOME);
            case "expense" -> addOperation(args, TransactionType.EXPENSE);
            case "transfer" -> transfer(args);
            case "balance" -> printBalance();
            case "category" -> category(args);
            case "budget" -> printBudgets();
            case "stats" -> printStatistics(args);
            case "transactions" -> printTransactions(args);
            case "report" -> report(args);
            default -> throw new IllegalArgumentException(
                    "неизвестная команда: " + command + ". Введите help для справки");
        }
    }

    private void register(List<String> args) {
        requireArgs(args, 3, "register <логин> <пароль>");
        User user = finance.register(args.get(1), args.get(2));
        io.println("Пользователь «" + user.login() + "» зарегистрирован. Кошелёк создан.");
    }

    private void login(List<String> args) {
        requireArgs(args, 3, "login <логин> <пароль>");
        Optional<User> user = finance.authenticate(args.get(1), args.get(2));
        if (user.isEmpty()) {
            io.error("неверный логин или пароль");
            return;
        }
        currentLogin = user.get().login();
        if (finance.storageLoadError() != null) {
            io.error(finance.storageLoadError());
        }
        Wallet wallet = finance.walletOf(currentLogin);
        io.println("Вы вошли как " + currentLogin + ". Загружено операций: "
                + wallet.transactions().size() + ".");
    }

    private void logout() {
        if (currentLogin == null) {
            io.error("вы уже не в системе");
            return;
        }
        finance.saveAll();
        io.println("Вы вышли из учётной записи " + currentLogin);
        currentLogin = null;
    }

    private void addOperation(List<String> args, TransactionType type) {
        requireLogin();
        requireMinArgs(args, 3, type.name().toLowerCase(Locale.ROOT)
                + " <категория> <сумма> [комментарий]");
        String description = String.join(" ", args.subList(3, args.size()));
        if (type == TransactionType.INCOME) {
            finance.addIncome(currentLogin, args.get(1), args.get(2), description);
        } else {
            finance.addExpense(currentLogin, args.get(1), args.get(2), description);
        }
        io.println("Операция добавлена: " + type.displayName() + " "
                + Money.format(Money.parse(args.get(2))) + " — " + args.get(1));
    }

    private void transfer(List<String> args) {
        requireLogin();
        requireMinArgs(args, 3, "transfer <логин> <сумма> [комментарий]");
        String description = String.join(" ", args.subList(3, args.size()));
        finance.transfer(currentLogin, args.get(1), args.get(2), description);
    }

    private void printBalance() {
        requireLogin();
        Wallet wallet = finance.walletOf(currentLogin);
        io.println("Кошелёк " + currentLogin + ":");
        io.println("  Доходы:  " + Money.format(wallet.totalIncome()));
        io.println("  Расходы: " + Money.format(wallet.totalExpense()));
        io.println("  Баланс:  " + Money.format(wallet.balance()));
    }

    private void category(List<String> args) {
        requireLogin();
        requireMinArgs(args, 2, "category <list|add|rename|remove|budget> ...");
        String action = args.get(1).toLowerCase(Locale.ROOT);
        switch (action) {
            case "list" -> printCategories(args);
            case "add" -> {
                requireMinArgs(args, 4, "category add <имя> <income|expense> [бюджет]");
                finance.addCategory(currentLogin, args.get(2), args.get(3),
                        args.size() > 4 ? args.get(4) : null);
            }
            case "rename" -> {
                requireArgs(args, 5, "category rename <имя> <income|expense> <новое имя>");
                finance.renameCategory(currentLogin, args.get(2), args.get(3), args.get(4));
            }
            case "remove" -> {
                requireArgs(args, 4, "category remove <имя> <income|expense>");
                finance.removeCategory(currentLogin, args.get(2), args.get(3));
            }
            case "budget" -> {
                requireArgs(args, 4, "category budget <имя> <сумма|none>");
                finance.setBudget(currentLogin, args.get(2), args.get(3));
            }
            default -> throw new IllegalArgumentException("неизвестное действие с категорией: " + action);
        }
    }

    private void printCategories(List<String> args) {
        TransactionType type = args.size() > 2 ? TransactionType.parse(args.get(2)) : null;
        List<Category> categories = finance.categories(currentLogin, type);
        String label = type == null ? "" : " ("
                + (type == TransactionType.INCOME ? "доходы" : "расходы") + ")";
        io.println("Категории" + label + ":");
        CliTable table = new CliTable("Категория", "Тип", "Бюджет");
        for (Category category : categories) {
            table.row(category.name(), category.type().displayName(),
                    category.hasBudget() ? Money.format(category.budget()) : "не задан");
        }
        table.print(io);
    }

    private void printBudgets() {
        requireLogin();
        io.println("Бюджеты по категориям расходов:");
        CliTable table = new CliTable("Категория", "Потрачено", "Лимит", "Остаток");
        for (FinanceService.CategoryBudget item : finance.budgets(currentLogin)) {
            table.row(item.name(), Money.format(item.spent()),
                    item.budget() == null ? "не задан" : Money.format(item.budget()),
                    item.remaining() == null ? "—" : Money.format(item.remaining()));
        }
        table.print(io);
    }

    private void printStatistics(List<String> args) {
        requireLogin();
        StatsFilter filter = parseStatsFilter(args);
        Statistics statistics = finance.statistics(currentLogin, filter);
        io.println("══ Сводка ══");
        io.println("Доход: " + Money.format(statistics.income()));
        io.println("Расход: " + Money.format(statistics.expense()));
        io.println("Баланс кошелька: " + Money.format(statistics.walletBalance()));
        io.println("Операций: " + statistics.transactionCount());
        printCategoryTotals("Доходы по категориям:",
                withEmptyCategories(statistics.incomeByCategory(), TransactionType.INCOME, filter),
                statistics, false);
        printCategoryTotals("Расходы по категориям:",
                withEmptyCategories(statistics.expenseByCategory(), TransactionType.EXPENSE, filter),
                statistics, true);
        if (!statistics.warnings().isEmpty()) {
            io.println("Примечания:");
            statistics.warnings().forEach(warning -> io.println("  " + warning));
        }
    }

    /** Добавляет в сводку категории без операций, чтобы остаток был виден по каждой из них. */
    private Map<String, BigDecimal> withEmptyCategories(Map<String, BigDecimal> totals,
                                                        TransactionType type, StatsFilter filter) {
        Map<String, BigDecimal> result = new LinkedHashMap<>(totals);
        if (filter.type() != null && filter.type() != type) {
            return result;
        }
        List<String> requested = filter.categories().stream()
                .map(name -> name.toLowerCase(Locale.ROOT))
                .toList();
        for (Category category : finance.categories(currentLogin, type)) {
            if (!requested.isEmpty() && !requested.contains(category.name().toLowerCase(Locale.ROOT))) {
                continue;
            }
            result.putIfAbsent(category.name(), Money.zero());
        }
        return result;
    }

    private void printCategoryTotals(String title, Map<String, BigDecimal> totals,
                                     Statistics statistics, boolean budgets) {
        io.println(title);
        CliTable table = budgets
                ? new CliTable("Категория", "Сумма", "Оставшийся бюджет")
                : new CliTable("Категория", "Сумма");
        totals.forEach((name, amount) -> {
            if (budgets) {
                BigDecimal remaining = statistics.budgetsRemaining().get(name);
                table.row(name, Money.format(amount),
                        remaining == null ? "бюджет не задан" : Money.format(remaining));
            } else {
                table.row(name, Money.format(amount));
            }
        });
        table.print(io);
    }

    private StatsFilter parseStatsFilter(List<String> args) {
        StatsFilter filter = new StatsFilter();
        for (int i = 1; i < args.size(); i++) {
            String option = args.get(i).toLowerCase(Locale.ROOT);
            switch (option) {
                case "--type", "-t" -> {
                    requireNext(args, ++i, "--type income|expense");
                    filter.type(TransactionType.parse(args.get(i)));
                }
                case "--cats", "-c" -> {
                    requireNext(args, ++i, "--cats Еда,Такси");
                    filter.categories(Arrays.asList(args.get(i).split(",")));
                }
                case "--from" -> {
                    requireNext(args, ++i, "--from ГГГГ-ММ-ДД");
                    filter.from(LocalDate.parse(args.get(i)));
                }
                case "--to" -> {
                    requireNext(args, ++i, "--to ГГГГ-ММ-ДД");
                    filter.to(LocalDate.parse(args.get(i)));
                }
                default -> throw new IllegalArgumentException(
                        "неизвестный параметр: " + args.get(i) + ". См. help");
            }
        }
        return filter;
    }

    private void printTransactions(List<String> args) {
        requireLogin();
        String category = null;
        int limit = 20;
        if (args.size() >= 2) {
            if (args.get(1).matches("\\d+")) {
                limit = Integer.parseInt(args.get(1));
            } else {
                category = args.get(1);
            }
        }
        if (args.size() >= 3) {
            limit = Integer.parseInt(args.get(2));
        }
        List<Transaction> transactions = finance.transactions(currentLogin, category, limit);
        io.println("Последние операции" + (category == null ? "" : " в категории «" + category + "»") + ":");
        CliTable table = new CliTable("Дата и время", "Тип", "Категория", "Сумма", "Комментарий");
        transactions.forEach(transaction -> table.row(
                transaction.timestamp().toString(), transaction.type().displayName(),
                transaction.category(), Money.format(transaction.amount()), transaction.description()));
        table.print(io);
    }

    private void report(List<String> args) {
        requireLogin();
        requireMinArgs(args, 4, "report <export|import> <csv|json> <файл>");
        String action = args.get(1).toLowerCase(Locale.ROOT);
        Path file = Path.of(args.get(3));
        if (action.equals("export")) {
            Report report = Report.from(finance.walletOf(currentLogin), java.time.Clock.systemDefaultZone());
            Path saved = reports.exportTo(report, args.get(2), file);
            io.println("Отчёт экспортирован в " + saved.toAbsolutePath());
        } else if (action.equals("import")) {
            Report report = reports.importFrom(args.get(2), file);
            if (report.owner() != null && !report.owner().equals(currentLogin)
                    && !report.owner().equals("imported")) {
                io.println("Внимание: отчёт принадлежит пользователю " + report.owner()
                        + ", данные импортируются в кошелёк " + currentLogin);
            }
            finance.replaceWalletData(currentLogin, report.categories(), report.transactions(),
                    report.initialBalance());
            io.println("Импортировано операций: " + report.transactions().size()
                    + ", категорий: " + report.categories().size());
            if (args.get(2).equalsIgnoreCase("csv")) {
                io.println("Примечание: CSV не содержит бюджеты — они не восстановлены; "
                        + "начальный баланс оставлен без изменений.");
            }
        } else {
            throw new IllegalArgumentException("неизвестное действие с отчётом: " + action);
        }
    }

    private void shutdown() {
        if (!running) {
            return;
        }
        finance.saveAll();
        running = false;
        io.println("Данные сохранены. До встречи!");
    }

    private void requireLogin() {
        if (currentLogin == null) {
            throw new IllegalArgumentException("сначала войдите: login <логин> <пароль>");
        }
    }

    private static void requireArgs(List<String> args, int expected, String usage) {
        if (args.size() != expected) {
            throw new IllegalArgumentException("использование: " + usage);
        }
    }

    private static void requireMinArgs(List<String> args, int minimum, String usage) {
        if (args.size() < minimum) {
            throw new IllegalArgumentException("использование: " + usage);
        }
    }

    private static void requireNext(List<String> args, int index, String usage) {
        if (index >= args.size()) {
            throw new IllegalArgumentException("использование: " + usage);
        }
    }
}
