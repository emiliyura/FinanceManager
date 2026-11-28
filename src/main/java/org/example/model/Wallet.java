package org.example.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import org.example.util.Money;

/**
 * Кошелёк авторизованного пользователя: категории, бюджеты и все операции.
 * Все данные хранятся в памяти приложения; экземпляр привязан к логину владельца.
 */
public final class Wallet {

    private final String ownerLogin;
    private BigDecimal initialBalance;
    private final List<Category> categories = new ArrayList<>();
    private final List<Transaction> transactions = new ArrayList<>();
    private long nextTransactionId = 1;

    public Wallet(String ownerLogin) {
        if (ownerLogin == null || ownerLogin.isBlank()) {
            throw new IllegalArgumentException("логин владельца кошелька не указан");
        }
        this.ownerLogin = ownerLogin;
        this.initialBalance = Money.zero();
    }

    public String ownerLogin() {
        return ownerLogin;
    }

    public BigDecimal initialBalance() {
        return initialBalance;
    }

    public void setInitialBalance(BigDecimal initialBalance) {
        this.initialBalance = initialBalance == null ? Money.zero() : Money.normalize(initialBalance);
    }

    public List<Category> categories() {
        return Collections.unmodifiableList(categories);
    }

    public List<Transaction> transactions() {
        return Collections.unmodifiableList(transactions);
    }

    public long nextTransactionId() {
        return nextTransactionId;
    }

    public Optional<Category> findCategory(String name, TransactionType type) {
        if (name == null) {
            return Optional.empty();
        }
        return categories.stream()
                .filter(category -> category.type() == type)
                .filter(category -> category.name().equalsIgnoreCase(name.trim()))
                .findFirst();
    }

    public void addCategory(Category category) {
        if (findCategory(category.name(), category.type()).isPresent()) {
            throw new IllegalArgumentException("категория уже существует: " + category.name());
        }
        categories.add(category.copy());
    }

    public boolean removeCategory(String name, TransactionType type) {
        return findCategory(name, type).map(categories::remove).orElse(false);
    }

    /** Переименовывает категорию и сохраняет исторический смысл операций. */
    public void renameCategory(String oldName, TransactionType type, String newName) {
        Category category = findCategory(oldName, type)
                .orElseThrow(() -> new IllegalArgumentException("категория не найдена: " + oldName));
        if (findCategory(newName, type).filter(other -> other != category).isPresent()) {
            throw new IllegalArgumentException("категория уже существует: " + newName);
        }
        String trimmed = newName.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException("новое название категории не может быть пустым");
        }
        String previousName = category.name();
        category.setName(trimmed);
        for (int i = 0; i < transactions.size(); i++) {
            Transaction old = transactions.get(i);
            if (old.type() == type && old.category().equalsIgnoreCase(previousName)) {
                transactions.set(i, new Transaction(old.id(), old.type(), trimmed, old.amount(),
                        old.description(), old.timestamp()));
            }
        }
    }

    public Transaction addTransaction(TransactionType type, String category, BigDecimal amount,
                                      String description, LocalDateTime timestamp) {
        Transaction transaction = new Transaction(nextTransactionId++, type, category, amount,
                description, timestamp);
        transactions.add(transaction);
        return transaction;
    }

    /** Добавляет операцию с сохранением её идентификатора (при загрузке из файла). */
    public void addRestoredTransaction(Transaction transaction) {
        if (transactions.stream().anyMatch(item -> item.id() == transaction.id())) {
            throw new IllegalArgumentException("дубликат идентификатора операции: " + transaction.id());
        }
        transactions.add(transaction);
        if (transaction.id() >= nextTransactionId) {
            nextTransactionId = transaction.id() + 1;
        }
    }

    /** Полностью заменяет данные кошелька (используется при импорте отчёта). */
    public void replaceData(Collection<Category> newCategories, Collection<Transaction> newTransactions) {
        List<Category> copiedCategories = newCategories.stream().map(Category::copy).toList();
        List<Transaction> copiedTransactions = new ArrayList<>(newTransactions);
        long uniqueCategories = copiedCategories.stream()
                .map(category -> category.type().name() + ":" + category.name().toLowerCase(java.util.Locale.ROOT))
                .distinct()
                .count();
        if (uniqueCategories != copiedCategories.size()) {
            throw new IllegalArgumentException("в отчёте есть дубликаты категорий");
        }
        if (copiedTransactions.stream().map(Transaction::id).distinct().count() != copiedTransactions.size()) {
            throw new IllegalArgumentException("в отчёте есть дубликаты идентификаторов операций");
        }
        long maxId = copiedTransactions.stream().mapToLong(Transaction::id).max().orElse(0);
        categories.clear();
        categories.addAll(copiedCategories);
        transactions.clear();
        transactions.addAll(copiedTransactions);
        nextTransactionId = maxId + 1;
    }

    public BigDecimal totalIncome() {
        return sum(TransactionType.INCOME);
    }

    public BigDecimal totalExpense() {
        return sum(TransactionType.EXPENSE);
    }

    public BigDecimal balance() {
        return Money.normalize(initialBalance.add(totalIncome()).subtract(totalExpense()));
    }

    public BigDecimal spentByCategory(String name) {
        return Money.normalize(transactions.stream()
                .filter(transaction -> transaction.type() == TransactionType.EXPENSE)
                .filter(transaction -> transaction.category().equalsIgnoreCase(name.trim()))
                .map(Transaction::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    private BigDecimal sum(TransactionType type) {
        return Money.normalize(transactions.stream()
                .filter(transaction -> transaction.type() == type)
                .map(Transaction::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
    }
}
