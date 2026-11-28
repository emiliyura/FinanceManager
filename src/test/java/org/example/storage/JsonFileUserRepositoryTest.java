package org.example.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.example.model.Category;
import org.example.model.TransactionType;
import org.example.model.User;
import org.example.model.Wallet;
import org.example.service.AlertService;
import org.example.service.FinanceService;
import org.example.service.PasswordHasher;
import org.example.util.Money;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class JsonFileUserRepositoryTest {

    @TempDir
    Path tempDir;

    @Test
    void savesAndLoadsWalletWithOperationsAndBudgets() throws Exception {
        Path file = tempDir.resolve("users.json");
        JsonFileUserRepository repository = new JsonFileUserRepository(file);
        Wallet wallet = new Wallet("ivan");
        Category food = new Category("Еда", TransactionType.EXPENSE, Money.parse("4000"));
        wallet.addCategory(food);
        var transaction = wallet.addTransaction(TransactionType.EXPENSE, "Еда",
                Money.parse("300.50"), "обед \"дома\"", Instant.parse("2026-01-15T12:00:00Z")
                        .atZone(Clock.systemUTC().getZone()).toLocalDateTime());
        repository.save(new User("ivan", "hash", wallet));

        JsonFileUserRepository reloaded = new JsonFileUserRepository(file);
        User loaded = reloaded.findByLogin("ivan").orElseThrow();
        assertNull(reloaded.loadError());
        assertEquals(1, reloaded.findAll().size());
        assertEquals("hash", loaded.passwordHash());
        assertEquals(new BigDecimal("4000.00"), loaded.wallet()
                .findCategory("Еда", TransactionType.EXPENSE).orElseThrow().budget());
        assertEquals(transaction, loaded.wallet().transactions().get(0));
        assertEquals(2, loaded.wallet().nextTransactionId());
    }

    @Test
    void updatesExistingUser() {
        Path file = tempDir.resolve("users.json");
        JsonFileUserRepository repository = new JsonFileUserRepository(file);
        repository.save(new User("ivan", "hash1", new Wallet("ivan")));
        repository.save(new User("ivan", "hash2", new Wallet("ivan")));

        JsonFileUserRepository reloaded = new JsonFileUserRepository(file);
        assertEquals(1, reloaded.findAll().size());
        assertEquals("hash2", reloaded.findByLogin("ivan").orElseThrow().passwordHash());
    }

    @Test
    void reportsCorruptedFileAndStartsEmpty() throws Exception {
        Path file = tempDir.resolve("users.json");
        Files.writeString(file, "{ this is not json", StandardCharsets.UTF_8);

        JsonFileUserRepository repository = new JsonFileUserRepository(file);
        assertNotNull(repository.loadError());
        assertTrue(repository.findAll().isEmpty());
        assertTrue(repository.loadError().contains("Не удалось загрузить данные"));
    }

    @Test
    void authenticationReloadsDataChangedByAnotherProcess() {
        Path file = tempDir.resolve("users.json");
        JsonFileUserRepository first = new JsonFileUserRepository(file);
        FinanceService serviceOne = new FinanceService(first, new PasswordHasher(),
                new AlertService(), Clock.systemUTC());
        serviceOne.register("ivan", "secret");
        serviceOne.addIncome("ivan", "Зарплата", "100", "");

        JsonFileUserRepository second = new JsonFileUserRepository(file);
        FinanceService serviceTwo = new FinanceService(second, new PasswordHasher(),
                new AlertService(), Clock.systemUTC());
        serviceTwo.addIncome("ivan", "Бонус", "50", "");

        assertTrue(serviceOne.authenticate("ivan", "secret").isPresent());
        assertEquals(new BigDecimal("150.00"), serviceOne.walletOf("ivan").totalIncome());
    }

    @Test
    void saveAllWritesEveryUser() {
        Path file = tempDir.resolve("users.json");
        JsonFileUserRepository repository = new JsonFileUserRepository(file);
        repository.saveAll(List.of(new User("a", "1", new Wallet("a")),
                new User("b", "2", new Wallet("b"))));

        JsonFileUserRepository reloaded = new JsonFileUserRepository(file);
        assertEquals(2, reloaded.findAll().size());
        assertTrue(reloaded.existsByLogin("b"));
    }
}
