package org.example.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.example.model.User;
import org.example.support.InMemoryUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class FinanceServiceTest {

    private InMemoryUserRepository repository;
    private List<String> alerts;
    private FinanceService service;

    @BeforeEach
    void setUp() {
        repository = new InMemoryUserRepository();
        alerts = new ArrayList<>();
        AlertService alertService = new AlertService();
        alertService.addListener(alerts::add);
        service = new FinanceService(repository, new PasswordHasher(), alertService,
                Clock.fixed(Instant.parse("2026-01-15T12:00:00Z"), Clock.systemUTC().getZone()));
        service.register("ivan", "secret");
    }

    @Test
    void registersUserWithDefaultCategoriesAndAuthenticates() {
        User user = repository.findByLogin("ivan").orElseThrow();
        assertEquals(8, user.wallet().categories().size());
        assertTrue(service.authenticate("ivan", "secret").isPresent());
        assertTrue(service.authenticate("ivan", "wrong").isEmpty());
        assertTrue(service.authenticate("unknown", "secret").isEmpty());
    }

    @Test
    void rejectsDuplicateLoginAndShortPassword() {
        assertThrows(IllegalArgumentException.class, () -> service.register("ivan", "secret2"));
        assertThrows(IllegalArgumentException.class, () -> service.register("petr", "123"));
    }

    @Test
    void addsIncomeAndExpenseAndRecalculatesTotals() {
        service.addIncome("ivan", "Зарплата", "20000", "январь");
        service.addExpense("ivan", "Еда", "300.50", "обед");
        service.addExpense("ivan", "Такси", "1500", "");

        var wallet = service.walletOf("ivan");
        assertEquals(new BigDecimal("20000.00"), wallet.totalIncome());
        assertEquals(new BigDecimal("1800.50"), wallet.totalExpense());
        assertEquals(new BigDecimal("18199.50"), wallet.balance());
        assertEquals(List.of(1L, 2L, 3L), wallet.transactions().stream().map(t -> t.id()).toList());
    }

    @Test
    void rejectsUnknownCategoryWithHelpfulMessage() {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.addExpense("ivan", "Неизвестная", "100", ""));
        assertTrue(exception.getMessage().contains("не найдена"));
        assertTrue(exception.getMessage().contains("category add"));
    }

    @Test
    void rejectsInvalidAmounts() {
        assertThrows(IllegalArgumentException.class,
                () -> service.addExpense("ivan", "Еда", "-5", ""));
        assertThrows(IllegalArgumentException.class,
                () -> service.addExpense("ivan", "Еда", "10.123", ""));
        assertThrows(IllegalArgumentException.class,
                () -> service.addExpense("ivan", "Еда", "abc", ""));
    }

    @Test
    void warnsAboutEightyPercentAndBudgetOverrun() {
        service.setBudget("ivan", "Еда", "1000");
        service.addExpense("ivan", "Еда", "800", "");
        assertTrue(alerts.stream().anyMatch(message -> message.contains("80%")));

        service.addExpense("ivan", "Еда", "300", "");
        assertTrue(alerts.stream().anyMatch(message -> message.contains("Превышен бюджет")));
    }

    @Test
    void warnsWhenExpensesExceedIncomeAndBalanceGoesNegative() {
        service.addIncome("ivan", "Зарплата", "1000", "");
        service.addExpense("ivan", "Еда", "1200", "");
        assertTrue(alerts.stream().anyMatch(message -> message.contains("Расходы превысили доходы")));
        assertTrue(alerts.stream().anyMatch(message -> message.contains("отрицательным")));
    }

    @Test
    void calculatesStatisticsForSeveralCategoriesAndWarnsAboutUnknown() {
        service.addIncome("ivan", "Зарплата", "20000", "");
        service.addIncome("ivan", "Бонус", "3000", "");
        service.addExpense("ivan", "Еда", "300", "");
        service.addExpense("ivan", "Такси", "1500", "");
        service.addExpense("ivan", "Развлечения", "900", "");

        Statistics statistics = service.statistics("ivan", new StatsFilter()
                .categories(List.of("Еда", "Такси", "Нет такой")));

        assertEquals(new BigDecimal("0.00"), statistics.income());
        assertEquals(new BigDecimal("1800.00"), statistics.expense());
        assertEquals(2, statistics.transactionCount());
        assertTrue(statistics.warnings().stream().anyMatch(message -> message.contains("Нет такой")));
    }

    @Test
    void calculatesStatisticsByTypeAndPeriod() {
        service.addIncome("ivan", "Зарплата", "20000", "");
        service.addExpense("ivan", "Еда", "300", "");

        Statistics january = service.statistics("ivan", new StatsFilter()
                .type(org.example.model.TransactionType.EXPENSE)
                .from(LocalDate.of(2026, 1, 1))
                .to(LocalDate.of(2026, 1, 31)));
        assertEquals(new BigDecimal("300.00"), january.expense());
        assertEquals(new BigDecimal("0.00"), january.income());

        Statistics february = service.statistics("ivan", new StatsFilter()
                .from(LocalDate.of(2026, 2, 1)));
        assertEquals(0, february.transactionCount());
        assertTrue(february.warnings().stream().anyMatch(message -> message.contains("не найдено")));
    }

    @Test
    void rejectsInvalidPeriod() {
        assertThrows(IllegalArgumentException.class, () -> service.statistics("ivan", new StatsFilter()
                .from(LocalDate.of(2026, 2, 1))
                .to(LocalDate.of(2026, 1, 1))));
    }

    @Test
    void transferRecordsExpenseForSenderAndIncomeForRecipient() {
        service.register("petr", "secret");
        service.addIncome("ivan", "Зарплата", "10000", "");

        service.transfer("ivan", "petr", "500", "долг");

        assertEquals(new BigDecimal("500.00"), service.walletOf("ivan").spentByCategory("Переводы"));
        assertEquals(new BigDecimal("500.00"), service.walletOf("petr").totalIncome());
        assertEquals(new BigDecimal("9500.00"), service.walletOf("ivan").balance());
        assertTrue(alerts.stream().anyMatch(message -> message.contains("Перевод")));
        assertThrows(IllegalArgumentException.class, () -> service.transfer("ivan", "ivan", "1", ""));
    }

    @Test
    void editsBudgetsAndCategoriesWithValidation() {
        service.setBudget("ivan", "Еда", "4000");
        service.renameCategory("ivan", "Еда", "expense", "Продукты");

        Optional<org.example.model.Category> renamed = service.walletOf("ivan")
                .findCategory("Продукты", org.example.model.TransactionType.EXPENSE);
        assertTrue(renamed.isPresent());
        assertEquals(new BigDecimal("4000.00"), renamed.orElseThrow().budget());

        service.setBudget("ivan", "Продукты", "none");
        assertTrue(service.walletOf("ivan")
                .findCategory("Продукты", org.example.model.TransactionType.EXPENSE)
                .orElseThrow().budget() == null);

        service.addExpense("ivan", "Продукты", "100", "");
        assertThrows(IllegalArgumentException.class,
                () -> service.removeCategory("ivan", "Продукты", "expense"));
    }

    @Test
    void statisticsContainsRemainingBudget() {
        service.setBudget("ivan", "Еда", "4000");
        service.addExpense("ivan", "Еда", "800", "");

        Statistics statistics = service.statistics("ivan", new StatsFilter());
        assertEquals(new BigDecimal("3200.00"), statistics.budgetsRemaining().get("Еда"));
        assertEquals(new BigDecimal("800.00"), statistics.expenseByCategory().get("Еда"));
    }

    @Test
    void doesNotAllowIncomeCategoryBudget() {
        assertThrows(IllegalArgumentException.class, () -> service.addCategory("ivan", "Бонус2", "income", "100"));
    }
}
