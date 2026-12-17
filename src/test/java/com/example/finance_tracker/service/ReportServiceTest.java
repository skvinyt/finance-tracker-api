package com.example.finance_tracker.service;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;

import com.example.finance_tracker.dto.TransactionDto;
import com.example.finance_tracker.entity.Account;
import com.example.finance_tracker.entity.Transaction;
import com.example.finance_tracker.entity.TransactionType;
import com.example.finance_tracker.repository.TransactionRepository;
import com.example.finance_tracker.strategy.CategoryReportStrategy;
import com.example.finance_tracker.strategy.MonthlyReportStrategy;

@ExtendWith(MockitoExtension.class)
class ReportServiceTest {

    @Mock
    private TransactionRepository transactionRepository;

    private ReportService reportService;

    @BeforeEach
    void setUp() {
        reportService = new ReportService(
                transactionRepository,
                List.of(new CategoryReportStrategy(), new MonthlyReportStrategy())
        );
    }

    @Test
    void generateReport_shouldGroupExpensesByCategory() {
        when(transactionRepository.findAll()).thenReturn(List.of(
                transaction(1L, TransactionType.EXPENSE, "Food", "100.00", "2026-01-15T10:00:00Z"),
                transaction(2L, TransactionType.EXPENSE, "Transport", "50.00", "2026-01-16T10:00:00Z"),
                transaction(3L, TransactionType.EXPENSE, null, "25.00", "2026-01-17T10:00:00Z"),
                transaction(4L, TransactionType.INCOME, "Salary", "200.00", "2026-01-18T10:00:00Z")
        ));

        Map<String, Object> report = reportService.generateReport("CATEGORY_EXPENSES");

        assertThat(report).containsEntry("type", "CATEGORY_EXPENSES");
        @SuppressWarnings("unchecked")
        Map<String, BigDecimal> data = (Map<String, BigDecimal>) report.get("data");
        assertThat(data).containsOnlyKeys("Food", "Transport", "Без категории");
        assertThat(data.get("Food")).isEqualByComparingTo("100.00");
        assertThat(data.get("Transport")).isEqualByComparingTo("50.00");
        assertThat(data.get("Без категории")).isEqualByComparingTo("25.00");
    }

    @Test
    void generateReport_shouldGroupByMonthAndType() {
        when(transactionRepository.findAll()).thenReturn(List.of(
                transaction(1L, TransactionType.INCOME, "Salary", "1000.00", "2026-01-15T10:00:00Z"),
                transaction(2L, TransactionType.EXPENSE, "Food", "200.00", "2026-01-16T10:00:00Z"),
                transaction(3L, TransactionType.INCOME, "Salary", "500.00", "2026-02-01T10:00:00Z")
        ));

        Map<String, Object> report = reportService.generateReport("MONTHLY_BALANCE");

        assertThat(report).containsEntry("type", "MONTHLY_BALANCE");
        @SuppressWarnings("unchecked")
        Map<String, Map<String, BigDecimal>> data =
                (Map<String, Map<String, BigDecimal>>) report.get("data");
        assertThat(data).containsOnlyKeys("2026-01", "2026-02");
        assertThat(data.get("2026-01").get("INCOME")).isEqualByComparingTo("1000.00");
        assertThat(data.get("2026-01").get("EXPENSE")).isEqualByComparingTo("200.00");
        assertThat(data.get("2026-02").get("INCOME")).isEqualByComparingTo("500.00");
    }

    @Test
    void generateReport_shouldRejectUnknownType() {
        assertThatThrownBy(() -> reportService.generateReport("UNKNOWN"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Неизвестный тип отчёта");
    }

    @Test
    void findTop3Expenses_shouldReturnLargestExpensesDescending() {
        when(transactionRepository.findAll()).thenReturn(List.of(
                transaction(1L, TransactionType.EXPENSE, "A", "10.00", "2026-01-01T10:00:00Z"),
                transaction(2L, TransactionType.EXPENSE, "B", "50.00", "2026-01-02T10:00:00Z"),
                transaction(3L, TransactionType.EXPENSE, "C", "30.00", "2026-01-03T10:00:00Z"),
                transaction(4L, TransactionType.EXPENSE, "D", "20.00", "2026-01-04T10:00:00Z"),
                transaction(5L, TransactionType.INCOME, "Salary", "1000.00", "2026-01-05T10:00:00Z")
        ));

        List<TransactionDto> top = reportService.findTop3Expenses();

        assertThat(top).hasSize(3);
        assertThat(top.get(0).getAmount()).isEqualByComparingTo("50.00");
        assertThat(top.get(1).getAmount()).isEqualByComparingTo("30.00");
        assertThat(top.get(2).getAmount()).isEqualByComparingTo("20.00");
    }

    private Transaction transaction(Long id, TransactionType type, String category,
                                    String amount, String createdAt) {
        Account account = new Account();
        account.setId(1L);

        Transaction transaction = new Transaction();
        transaction.setId(id);
        transaction.setAccount(account);
        transaction.setType(type);
        transaction.setCategory(category);
        transaction.setAmount(new BigDecimal(amount));
        transaction.setCreatedAt(OffsetDateTime.parse(createdAt));
        return transaction;
    }
}
