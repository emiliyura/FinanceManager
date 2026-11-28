package org.example.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.example.model.Category;
import org.example.model.Transaction;
import org.example.model.TransactionType;
import org.example.model.User;
import org.example.model.Wallet;
import org.example.storage.UserRepository;
import org.example.util.Money;

/** Бизнес-логика управления личными финансами. Не зависит от способа ввода/вывода. */
public final class FinanceService {

    public static final String TRANSFER_CATEGORY = "Переводы";

    private static final List<String> DEFAULT_EXPENSE_CATEGORIES =
            List.of("Еда", "Развлечения", "Коммунальные услуги", "Такси", TRANSFER_CATEGORY);
    private static final List<String> DEFAULT_INCOME_CATEGORIES =
            List.of("Зарплата", "Бонус", TRANSFER_CATEGORY);
    private static final BigDecimal WARNING_THRESHOLD = new BigDecimal("0.8");

    private final UserRepository repository;
    private final PasswordHasher passwordHasher;
    private final AlertService alerts;
    private final Clock clock;

    public FinanceService(UserRepository repository, PasswordHasher passwordHasher,
                          AlertService alerts, Clock clock) {
        this.repository = repository;
        this.passwordHasher = passwordHasher;
        this.alerts = alerts;
        this.clock = clock;
    }

    public record CategoryBudget(String name, BigDecimal budget, BigDecimal spent, BigDecimal remaining) {
    }

    /** Регистрирует пользователя и создаёт для него кошелёк с базовыми категориями. */
    public User register(String login, String password) {
        String normalizedLogin = validateLogin(login);
        validatePassword(password);
        if (repository.existsByLogin(normalizedLogin)) {
            throw new IllegalArgumentException("пользователь уже существует: " + normalizedLogin);
        }
        Wallet wallet = new Wallet(normalizedLogin);
        DEFAULT_EXPENSE_CATEGORIES.forEach(name -> wallet.addCategory(new Category(name, TransactionType.EXPENSE)));
        DEFAULT_INCOME_CATEGORIES.forEach(name -> wallet.addCategory(new Category(name, TransactionType.INCOME)));
        User user = new User(normalizedLogin, passwordHasher.hash(normalizedLogin, password), wallet);
        repository.save(user);
        return user;
    }

    public Optional<User> authenticate(String login, String password) {
        if (login == null || login.isBlank() || password == null || password.isBlank()) {
            return Optional.empty();
        }
        repository.reload();
        return repository.findByLogin(login.trim()).filter(user ->
                user.passwordHash().equals(passwordHasher.hash(user.login(), password)));
    }

    public String storageLoadError() {
        return repository.loadError();
    }

    public User requireUser(String login) {
        if (login == null || login.isBlank()) {
            throw new IllegalArgumentException("сначала войдите в приложение");
        }
        return repository.findByLogin(login)
                .orElseThrow(() -> new IllegalArgumentException("пользователь не найден: " + login));
    }

    public void addIncome(String login, String category, String amount, String description) {
        addOperation(login, TransactionType.INCOME, category, amount, description);
    }

    public void addExpense(String login, String category, String amount, String description) {
        addOperation(login, TransactionType.EXPENSE, category, amount, description);
    }

    /** Перевод между пользователями: расход отправителя и доход получателя. */
    public void transfer(String fromLogin, String toLogin, String amountRaw, String description) {
        User sender = requireUser(fromLogin);
        User recipient = requireUser(toLogin);
        if (sender.login().equals(recipient.login())) {
            throw new IllegalArgumentException("нельзя перевести деньги самому себе");
        }
        BigDecimal amount = Money.parse(amountRaw);
        ensureCategory(sender.wallet(), TRANSFER_CATEGORY, TransactionType.EXPENSE);
        ensureCategory(recipient.wallet(), TRANSFER_CATEGORY, TransactionType.INCOME);

        BigDecimal expenseBefore = sender.wallet().totalExpense();
        BigDecimal spentBefore = sender.wallet().spentByCategory(TRANSFER_CATEGORY);
        BigDecimal incomeBefore = sender.wallet().totalIncome();
        BigDecimal balanceBefore = sender.wallet().balance();

        LocalDateTime now = LocalDateTime.now(clock);
        sender.wallet().addTransaction(TransactionType.EXPENSE, TRANSFER_CATEGORY, amount, description, now);
        recipient.wallet().addTransaction(TransactionType.INCOME, TRANSFER_CATEGORY, amount, description, now);
        repository.save(sender);
        repository.save(recipient);

        checkAlerts(sender.wallet(), TransactionType.EXPENSE, TRANSFER_CATEGORY,
                expenseBefore, incomeBefore, balanceBefore, spentBefore);
        alerts.notifyUser("Перевод " + Money.format(amount) + " пользователю " + recipient.login()
                + " выполнен");
    }

    public void addCategory(String login, String name, String typeRaw, String budgetRaw) {
        User user = requireUser(login);
        TransactionType type = TransactionType.parse(typeRaw);
        BigDecimal budget = budgetRaw == null || budgetRaw.isBlank() ? null : Money.parse(budgetRaw);
        user.wallet().addCategory(new Category(name, type, budget));
        repository.save(user);
        alerts.notifyUser("Категория «" + name.trim() + "» добавлена");
    }

    public void setBudget(String login, String category, String budgetRaw) {
        User user = requireUser(login);
        Category found = user.wallet().findCategory(category, TransactionType.EXPENSE)
                .orElseThrow(() -> new IllegalArgumentException(
                        "категория расходов не найдена: " + category));
        if (budgetRaw == null || budgetRaw.equalsIgnoreCase("none")
                || budgetRaw.equalsIgnoreCase("сбросить")) {
            found.setBudget(null);
        } else {
            found.setBudget(Money.parse(budgetRaw));
        }
        repository.save(user);
        alerts.notifyUser("Бюджет категории «" + found.name() + "» обновлён");
    }

    public void renameCategory(String login, String oldName, String typeRaw, String newName) {
        User user = requireUser(login);
        TransactionType type = TransactionType.parse(typeRaw);
        user.wallet().renameCategory(oldName, type, newName);
        repository.save(user);
        alerts.notifyUser("Категория переименована: " + oldName + " → " + newName.trim());
    }

    public void removeCategory(String login, String name, String typeRaw) {
        User user = requireUser(login);
        TransactionType type = TransactionType.parse(typeRaw);
        boolean hasOperations = user.wallet().transactions().stream()
                .anyMatch(transaction -> transaction.type() == type
                        && transaction.category().equalsIgnoreCase(name.trim()));
        if (hasOperations) {
            throw new IllegalArgumentException(
                    "нельзя удалить категорию, по которой уже есть операции");
        }
        if (!user.wallet().removeCategory(name, type)) {
            throw new IllegalArgumentException("категория не найдена: " + name);
        }
        repository.save(user);
        alerts.notifyUser("Категория удалена: " + name.trim());
    }

    public List<Category> categories(String login, TransactionType type) {
        Wallet wallet = requireUser(login).wallet();
        return wallet.categories().stream()
                .filter(category -> type == null || category.type() == type)
                .toList();
    }

    public List<CategoryBudget> budgets(String login) {
        Wallet wallet = requireUser(login).wallet();
        return wallet.categories().stream()
                .filter(category -> category.type() == TransactionType.EXPENSE)
                .map(category -> {
                    BigDecimal spent = wallet.spentByCategory(category.name());
                    BigDecimal remaining = category.hasBudget()
                            ? Money.normalize(category.budget().subtract(spent))
                            : null;
                    return new CategoryBudget(category.name(), category.budget(), spent, remaining);
                })
                .toList();
    }

    public Statistics statistics(String login, StatsFilter filter) {
        User user = requireUser(login);
        Wallet wallet = user.wallet();
        StatsFilter actualFilter = filter == null ? new StatsFilter() : filter;
        validatePeriod(actualFilter);

        List<String> requestedOriginal = actualFilter.categories();
        List<String> requested = requestedOriginal.stream()
                .map(name -> name.toLowerCase(Locale.ROOT))
                .toList();
        List<String> filterWarnings = new ArrayList<>();
        for (int i = 0; i < requested.size(); i++) {
            String name = requested.get(i);
            boolean found = wallet.categories().stream()
                    .anyMatch(category -> (actualFilter.type() == null || category.type() == actualFilter.type())
                            && category.name().toLowerCase(Locale.ROOT).equals(name));
            if (!found) {
                filterWarnings.add("Категория «" + requestedOriginal.get(i) + "» не найдена и пропущена");
            }
        }

        Statistics statistics = new Statistics();
        for (Transaction transaction : wallet.transactions()) {
            if (actualFilter.type() != null && transaction.type() != actualFilter.type()) {
                continue;
            }
            if (actualFilter.from() != null
                    && transaction.timestamp().toLocalDate().isBefore(actualFilter.from())) {
                continue;
            }
            if (actualFilter.to() != null
                    && transaction.timestamp().toLocalDate().isAfter(actualFilter.to())) {
                continue;
            }
            if (!requested.isEmpty() && !requested.contains(
                    transaction.category().toLowerCase(Locale.ROOT))) {
                continue;
            }
            statistics.add(transaction.category(), transaction.amount(),
                    transaction.type() == TransactionType.INCOME);
        }
        statistics.walletBalance(wallet.balance());

        for (Category category : wallet.categories()) {
            if (category.type() != TransactionType.EXPENSE || !category.hasBudget()) {
                continue;
            }
            if (!requested.isEmpty() && !requested.contains(category.name().toLowerCase(Locale.ROOT))) {
                continue;
            }
            statistics.budgetRemaining(category.name(),
                    category.budget().subtract(wallet.spentByCategory(category.name())));
        }
        if (statistics.transactionCount() == 0) {
            statistics.warn("Операций по выбранным условиям не найдено");
        }
        filterWarnings.forEach(statistics::warn);
        return statistics;
    }

    public List<Transaction> transactions(String login, String category, int limit) {
        if (limit < 1) {
            throw new IllegalArgumentException("лимит должен быть положительным числом");
        }
        return requireUser(login).wallet().transactions().stream()
                .filter(transaction -> category == null || category.isBlank()
                        || transaction.category().equalsIgnoreCase(category.trim()))
                .sorted((left, right) -> right.timestamp().compareTo(left.timestamp()))
                .limit(limit)
                .toList();
    }

    /** Заменяет данные кошелька при импорте отчёта. */
    public void replaceWalletData(String login, Collection<Category> categories,
                                  Collection<Transaction> transactions) {
        replaceWalletData(login, categories, transactions, null);
    }

    /** Заменяет данные кошелька, при необходимости восстанавливая начальный баланс. */
    public void replaceWalletData(String login, Collection<Category> categories,
                                  Collection<Transaction> transactions, BigDecimal initialBalance) {
        User user = requireUser(login);
        for (Transaction transaction : transactions) {
            boolean found = categories.stream().anyMatch(category -> category.type() == transaction.type()
                    && category.name().equalsIgnoreCase(transaction.category()));
            if (!found) {
                throw new IllegalArgumentException("в отчёте есть операция без категории: "
                        + transaction.category());
            }
        }
        user.wallet().replaceData(categories, transactions);
        if (initialBalance != null) {
            user.wallet().setInitialBalance(initialBalance);
        }
        repository.save(user);
    }

    public Wallet walletOf(String login) {
        return requireUser(login).wallet();
    }

    public void saveAll() {
        repository.saveAll(repository.findAll());
    }

    private void addOperation(String login, TransactionType type, String category,
                              String amountRaw, String description) {
        User user = requireUser(login);
        BigDecimal amount = Money.parse(amountRaw);
        Wallet wallet = user.wallet();
        ensureCategory(wallet, category, type);

        BigDecimal expenseBefore = wallet.totalExpense();
        BigDecimal incomeBefore = wallet.totalIncome();
        BigDecimal balanceBefore = wallet.balance();
        BigDecimal spentBefore = type == TransactionType.EXPENSE
                ? wallet.spentByCategory(category)
                : Money.zero();

        wallet.addTransaction(type, category, amount, description, LocalDateTime.now(clock));
        repository.save(user);
        checkAlerts(wallet, type, category, expenseBefore, incomeBefore,
                balanceBefore, spentBefore);
    }

    private void ensureCategory(Wallet wallet, String name, TransactionType type) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("укажите категорию");
        }
        if (wallet.findCategory(name, type).isEmpty()) {
            throw new IllegalArgumentException("категория «" + name.trim() + "» не найдена. "
                    + "Создайте её командой: category add \"" + name.trim() + "\" "
                    + (type == TransactionType.INCOME ? "income" : "expense"));
        }
    }

    private void checkAlerts(Wallet wallet, TransactionType type, String category,
                             BigDecimal expenseBefore, BigDecimal incomeBefore,
                             BigDecimal balanceBefore, BigDecimal spentBefore) {
        if (type == TransactionType.EXPENSE) {
            Category found = wallet.findCategory(category, TransactionType.EXPENSE)
                    .orElseThrow();
            if (found.hasBudget()) {
                BigDecimal budget = found.budget();
                BigDecimal threshold = Money.normalize(budget.multiply(WARNING_THRESHOLD));
                BigDecimal spentAfter = wallet.spentByCategory(found.name());
                if (spentAfter.compareTo(budget) > 0) {
                    alerts.notifyUser("⚠ Превышен бюджет категории «" + found.name()
                            + "»: потрачено " + Money.format(spentAfter)
                            + " при лимите " + Money.format(budget));
                } else if (spentBefore.compareTo(threshold) < 0
                        && spentAfter.compareTo(threshold) >= 0) {
                    alerts.notifyUser("⚠ Достигнуто 80% бюджета категории «" + found.name()
                            + "»: потрачено " + Money.format(spentAfter)
                            + " из " + Money.format(budget));
                }
            }
            boolean wasOverExpense = expenseBefore.compareTo(incomeBefore) > 0;
            boolean isOverExpense = wallet.totalExpense().compareTo(wallet.totalIncome()) > 0;
            if (!wasOverExpense && isOverExpense) {
                alerts.notifyUser("⚠ Расходы превысили доходы: расходы "
                        + Money.format(wallet.totalExpense())
                        + ", доходы " + Money.format(wallet.totalIncome()));
            }
        }
        BigDecimal balanceAfter = wallet.balance();
        if (balanceBefore.signum() >= 0 && balanceAfter.signum() < 0) {
            alerts.notifyUser("⚠ Баланс кошелька стал отрицательным: "
                    + Money.format(balanceAfter));
        } else if (balanceBefore.signum() > 0 && balanceAfter.signum() == 0) {
            alerts.notifyUser("Баланс кошелька равен нулю");
        }
    }

    private void validatePeriod(StatsFilter filter) {
        LocalDate from = filter.from();
        LocalDate to = filter.to();
        if (from != null && to != null && from.isAfter(to)) {
            throw new IllegalArgumentException("дата «от» позже даты «до»");
        }
    }

    private String validateLogin(String login) {
        if (login == null || login.isBlank()) {
            throw new IllegalArgumentException("логин не может быть пустым");
        }
        String trimmed = login.trim();
        if (trimmed.length() < 3 || trimmed.length() > 64 || trimmed.chars().anyMatch(Character::isWhitespace)) {
            throw new IllegalArgumentException(
                    "логин должен содержать от 3 до 64 символов без пробелов");
        }
        return trimmed;
    }

    private void validatePassword(String password) {
        if (password == null || password.length() < 4) {
            throw new IllegalArgumentException("пароль должен содержать минимум 4 символа");
        }
    }
}
