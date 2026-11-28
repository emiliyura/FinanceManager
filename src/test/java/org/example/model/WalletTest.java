package org.example.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.example.util.Money;

class WalletTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 1, 15, 12, 0);

    @Test
    void calculatesTotalsAndBalance() {
        Wallet wallet = new Wallet("ivan");
        wallet.addTransaction(TransactionType.INCOME, "Зарплата", Money.parse("20000"), "", NOW);
        wallet.addTransaction(TransactionType.EXPENSE, "Еда", Money.parse("300.50"), "обед", NOW);
        wallet.addTransaction(TransactionType.EXPENSE, "Такси", Money.parse("1500"), "", NOW);

        assertEquals(new BigDecimal("20000.00"), wallet.totalIncome());
        assertEquals(new BigDecimal("1800.50"), wallet.totalExpense());
        assertEquals(new BigDecimal("18199.50"), wallet.balance());
    }

    @Test
    void countsExpensesByCategory() {
        Wallet wallet = new Wallet("ivan");
        wallet.addTransaction(TransactionType.EXPENSE, "Еда", Money.parse("300"), "", NOW);
        wallet.addTransaction(TransactionType.EXPENSE, "еда", Money.parse("500"), "", NOW);
        wallet.addTransaction(TransactionType.INCOME, "Еда", Money.parse("100"), "", NOW);

        assertEquals(new BigDecimal("800.00"), wallet.spentByCategory("Еда"));
    }

    @Test
    void sameNameAllowedForIncomeAndExpenseCategories() {
        Wallet wallet = new Wallet("ivan");
        wallet.addCategory(new Category("Переводы", TransactionType.INCOME));
        wallet.addCategory(new Category("Переводы", TransactionType.EXPENSE));

        assertTrue(wallet.findCategory("переводы", TransactionType.INCOME).isPresent());
        assertTrue(wallet.findCategory("переводы", TransactionType.EXPENSE).isPresent());
        assertThrows(IllegalArgumentException.class,
                () -> wallet.addCategory(new Category("Переводы", TransactionType.EXPENSE)));
    }

    @Test
    void renameUpdatesOnlyTransactionsOfItsType() {
        Wallet wallet = new Wallet("ivan");
        wallet.addCategory(new Category("Переводы", TransactionType.INCOME));
        wallet.addCategory(new Category("Переводы", TransactionType.EXPENSE));
        wallet.addTransaction(TransactionType.INCOME, "Переводы", Money.parse("100"), "", NOW);
        wallet.addTransaction(TransactionType.EXPENSE, "Переводы", Money.parse("50"), "", NOW);

        wallet.renameCategory("Переводы", TransactionType.EXPENSE, "Иные расходы");

        assertEquals("Иные расходы", wallet.transactions().get(1).category());
        assertEquals("Переводы", wallet.transactions().get(0).category());
    }

    @Test
    void removeCategoryAndStoreBudget() {
        Wallet wallet = new Wallet("ivan");
        Category food = new Category("Еда", TransactionType.EXPENSE, Money.parse("4000"));
        wallet.addCategory(food);
        assertEquals(new BigDecimal("4000.00"), wallet.findCategory("Еда", TransactionType.EXPENSE)
                .orElseThrow().budget());
        assertTrue(wallet.removeCategory("еда", TransactionType.EXPENSE));
        assertFalse(wallet.removeCategory("Еда", TransactionType.EXPENSE));
    }

    @Test
    void replaceDataRecalculatesNextTransactionId() {
        Wallet wallet = new Wallet("ivan");
        Transaction transaction = new Transaction(42, TransactionType.INCOME, "Зарплата",
                Money.parse("100"), "", NOW);
        wallet.replaceData(List.of(new Category("Зарплата", TransactionType.INCOME)), List.of(transaction));

        assertEquals(43, wallet.nextTransactionId());
        assertEquals(1, wallet.transactions().size());
    }
}
