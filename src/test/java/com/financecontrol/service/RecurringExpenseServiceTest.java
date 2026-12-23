package com.financecontrol.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.financecontrol.dto.MonthlyExpenseRequest;
import com.financecontrol.entity.ExpenseCategory;
import com.financecontrol.entity.MonthlyExpense;
import com.financecontrol.entity.PaymentStatus;
import com.financecontrol.entity.RecurringExpense;
import com.financecontrol.mapper.RecurringExpenseMapper;
import com.financecontrol.repository.MonthlyExpenseRepository;
import com.financecontrol.repository.RecurringExpenseRepository;
import com.financecontrol.security.AuthenticatedUserAccessor;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RecurringExpenseServiceTest {

	private static final Long USER_ID = 7L;
	private static final LocalDate JANUARY = LocalDate.of(2026, 1, 1);
	private static final LocalDate FEBRUARY = LocalDate.of(2026, 2, 1);

	@Mock
	private RecurringExpenseRepository recurringExpenseRepository;

	@Mock
	private MonthlyExpenseRepository monthlyExpenseRepository;

	@Mock
	private AuthenticatedUserAccessor authenticatedUserAccessor;

	@Spy
	private RecurringExpenseMapper recurringExpenseMapper;

	@InjectMocks
	private RecurringExpenseService service;

	private RecurringExpense recurring;

	@BeforeEach
	void setUp() {
		recurring = new RecurringExpense();
		recurring.setId(1L);
		recurring.setUserId(USER_ID);
		recurring.setCategory(ExpenseCategory.RENT);
		recurring.setAmount(new BigDecimal("1500.00"));
		recurring.setDueDay(31);
		recurring.setStartMonth(JANUARY);
		recurring.setGeneratedUntil(LocalDate.of(2026, 6, 1));
		lenient().when(authenticatedUserAccessor.requireUserId()).thenReturn(USER_ID);
		lenient().when(recurringExpenseRepository.lockByIdAndUserId(1L, USER_ID)).thenReturn(Optional.of(recurring));
	}

	@Test
	void updateFromShouldChangeLaterMonthsAndKeepDueDay() {
		MonthlyExpense march = expense(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31));
		when(monthlyExpenseRepository.findByRecurringExpenseIdAndReferenceMonthAfterAndPaymentStatus(
				1L, FEBRUARY, PaymentStatus.PENDING)).thenReturn(List.of(march));

		service.updateFrom(
				expense(FEBRUARY, LocalDate.of(2026, 2, 28)),
				request("1650.00", LocalDate.of(2026, 2, 28)));

		assertEquals(new BigDecimal("1650.00"), recurring.getAmount());
		assertEquals(31, recurring.getDueDay());
		assertEquals(new BigDecimal("1650.00"), march.getAmount());
		assertEquals(LocalDate.of(2026, 3, 31), march.getDueDate());
	}

	@Test
	void updateFromShouldMoveDueDayOfLaterMonths() {
		MonthlyExpense march = expense(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31));
		when(monthlyExpenseRepository.findByRecurringExpenseIdAndReferenceMonthAfterAndPaymentStatus(
				1L, FEBRUARY, PaymentStatus.PENDING)).thenReturn(List.of(march));

		service.updateFrom(
				expense(FEBRUARY, LocalDate.of(2026, 2, 28)),
				request("1500.00", LocalDate.of(2026, 2, 5)));

		assertEquals(5, recurring.getDueDay());
		assertEquals(LocalDate.of(2026, 3, 5), march.getDueDate());
	}

	@Test
	void endBeforeShouldCloseBillInPreviousMonth() {
		service.endBefore(expense(FEBRUARY, LocalDate.of(2026, 2, 28)));

		verify(monthlyExpenseRepository).deletePendingAfter(1L, JANUARY);
		assertEquals(JANUARY, recurring.getEndMonth());
		assertEquals(JANUARY, recurring.getGeneratedUntil());
	}

	@Test
	void endBeforeFirstMonthShouldDeleteBill() {
		service.endBefore(expense(JANUARY, LocalDate.of(2026, 1, 31)));

		verify(recurringExpenseRepository).delete(recurring);
	}

	@Test
	void changeEndShouldAllowRemovingEndAndRejectInvertedPeriod() {
		recurring.setEndMonth(FEBRUARY);

		service.changeEnd(1L, null);

		assertNull(recurring.getEndMonth());
		assertThrows(IllegalArgumentException.class, () -> service.changeEnd(1L, YearMonth.of(2025, 12)));
	}

	private MonthlyExpenseRequest request(String amount, LocalDate dueDate) {
		return new MonthlyExpenseRequest(
				"Aluguel", ExpenseCategory.RENT, new BigDecimal(amount), dueDate, PaymentStatus.PENDING);
	}

	private MonthlyExpense expense(LocalDate referenceMonth, LocalDate dueDate) {
		MonthlyExpense expense = new MonthlyExpense();
		expense.setRecurringExpenseId(1L);
		expense.setReferenceMonth(referenceMonth);
		expense.setDueDate(dueDate);
		expense.setAmount(new BigDecimal("1500.00"));
		expense.setPaymentStatus(PaymentStatus.PENDING);
		return expense;
	}
}
