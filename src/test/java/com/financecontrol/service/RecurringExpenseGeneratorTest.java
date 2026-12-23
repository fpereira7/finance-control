package com.financecontrol.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.financecontrol.entity.ExpenseCategory;
import com.financecontrol.entity.MonthlyExpense;
import com.financecontrol.entity.PaymentStatus;
import com.financecontrol.entity.RecurringExpense;
import com.financecontrol.repository.MonthlyExpenseRepository;
import com.financecontrol.repository.RecurringExpenseRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RecurringExpenseGeneratorTest {

	private static final Long USER_ID = 7L;

	@Mock
	private RecurringExpenseRepository recurringExpenseRepository;

	@Mock
	private MonthlyExpenseRepository monthlyExpenseRepository;

	@InjectMocks
	private RecurringExpenseGenerator generator;

	@Captor
	private ArgumentCaptor<List<MonthlyExpense>> saved;

	@Test
	void shouldCreateOnePendingExpensePerMissingMonth() {
		RecurringExpense recurring = recurring(31, LocalDate.of(2025, 12, 1), null);
		LocalDate target = LocalDate.of(2026, 3, 1);
		when(recurringExpenseRepository.lockNotGeneratedThrough(USER_ID, target)).thenReturn(List.of(recurring));

		generator.generateThrough(USER_ID, YearMonth.of(2026, 3));

		assertEquals(
				List.of(LocalDate.of(2026, 1, 31), LocalDate.of(2026, 2, 28), LocalDate.of(2026, 3, 31)),
				savedExpenses().stream().map(MonthlyExpense::getDueDate).toList());
		assertTrue(savedExpenses().stream().allMatch(e -> e.getPaymentStatus() == PaymentStatus.PENDING));
		assertEquals(target, recurring.getGeneratedUntil());
	}

	@Test
	void shouldStopAtEndMonth() {
		RecurringExpense recurring = recurring(10, LocalDate.of(2025, 12, 1), LocalDate.of(2026, 1, 1));
		when(recurringExpenseRepository.lockNotGeneratedThrough(USER_ID, LocalDate.of(2026, 3, 1)))
				.thenReturn(List.of(recurring));

		generator.generateThrough(USER_ID, YearMonth.of(2026, 3));

		assertEquals(1, savedExpenses().size());
		assertEquals(LocalDate.of(2026, 1, 1), recurring.getGeneratedUntil());
	}

	@Test
	void shouldSkipMonthsThatStillHaveAnExpense() {
		RecurringExpense recurring = recurring(10, LocalDate.of(2025, 12, 1), null);
		when(recurringExpenseRepository.lockNotGeneratedThrough(USER_ID, LocalDate.of(2026, 2, 1)))
				.thenReturn(List.of(recurring));
		when(monthlyExpenseRepository.findReferenceMonths(1L)).thenReturn(Set.of(LocalDate.of(2026, 1, 1)));

		generator.generateThrough(USER_ID, YearMonth.of(2026, 2));

		assertEquals(
				List.of(LocalDate.of(2026, 2, 10)),
				savedExpenses().stream().map(MonthlyExpense::getDueDate).toList());
	}

	@Test
	void shouldNotGenerateBeyondHorizon() {
		when(recurringExpenseRepository.lockNotGeneratedThrough(any(), any())).thenReturn(List.of());

		generator.generateThrough(USER_ID, YearMonth.of(2100, 1));

		verify(recurringExpenseRepository).lockNotGeneratedThrough(
				USER_ID,
				YearMonth.now().plusMonths(RecurringExpenseGenerator.MAX_MONTHS_AHEAD).atDay(1));
	}

	private List<MonthlyExpense> savedExpenses() {
		verify(monthlyExpenseRepository, org.mockito.Mockito.atLeastOnce()).saveAll(saved.capture());
		return saved.getValue();
	}

	private RecurringExpense recurring(int dueDay, LocalDate generatedUntil, LocalDate endMonth) {
		RecurringExpense recurring = new RecurringExpense();
		recurring.setId(1L);
		recurring.setUserId(USER_ID);
		recurring.setCategory(ExpenseCategory.RENT);
		recurring.setAmount(new BigDecimal("1500.00"));
		recurring.setDueDay(dueDay);
		recurring.setGeneratedUntil(generatedUntil);
		recurring.setEndMonth(endMonth);
		return recurring;
	}
}
