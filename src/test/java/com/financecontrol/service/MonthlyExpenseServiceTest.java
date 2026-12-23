package com.financecontrol.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.financecontrol.dto.MonthlyExpenseRequest;
import com.financecontrol.dto.MonthlyExpenseResponse;
import com.financecontrol.dto.RecurringMonthlyExpenseRequest;
import com.financecontrol.entity.ExpenseCategory;
import com.financecontrol.entity.MonthlyExpense;
import com.financecontrol.entity.PaymentStatus;
import com.financecontrol.exception.ResourceNotFoundException;
import com.financecontrol.mapper.MonthlyExpenseMapper;
import com.financecontrol.repository.MonthlyExpenseRepository;
import com.financecontrol.security.AuthenticatedUserAccessor;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.jpa.domain.Specification;

@ExtendWith(MockitoExtension.class)
class MonthlyExpenseServiceTest {

	private static final Long USER_ID = 7L;

	@Mock
	private MonthlyExpenseRepository monthlyExpenseRepository;

	@Mock
	private MonthlyExpenseMapper monthlyExpenseMapper;

	@Mock
	private AuthenticatedUserAccessor authenticatedUserAccessor;

	@Mock
	private RecurringExpenseGenerator recurringExpenseGenerator;

	@Mock
	private RecurringExpenseService recurringExpenseService;

	@InjectMocks
	private MonthlyExpenseService monthlyExpenseService;

	@BeforeEach
	void setUpUser() {
		lenient().when(authenticatedUserAccessor.requireUserId()).thenReturn(USER_ID);
	}

	@Test
	void createShouldPersistExpenseForCurrentUser() {
		MonthlyExpenseRequest request = new MonthlyExpenseRequest(
				null,
				ExpenseCategory.RENT,
				new BigDecimal("1500.00"),
				LocalDate.of(2026, 8, 10),
				PaymentStatus.PENDING);

		MonthlyExpense entity = new MonthlyExpense();
		MonthlyExpense saved = buildExpense(1L);
		MonthlyExpenseResponse response = buildResponse(1L);

		when(monthlyExpenseMapper.toEntity(request)).thenReturn(entity);
		when(monthlyExpenseRepository.save(entity)).thenReturn(saved);
		when(monthlyExpenseMapper.toResponse(saved)).thenReturn(response);

		MonthlyExpenseResponse result = monthlyExpenseService.create(request);

		ArgumentCaptor<MonthlyExpense> captor = ArgumentCaptor.forClass(MonthlyExpense.class);
		verify(monthlyExpenseRepository).save(captor.capture());
		assertEquals(USER_ID, captor.getValue().getUserId());
		assertEquals(1L, result.id());
	}

	@Test
	void findByIdShouldFailWhenMissingForUser() {
		when(monthlyExpenseRepository.findByIdAndUserId(99L, USER_ID)).thenReturn(Optional.empty());

		assertThrows(ResourceNotFoundException.class, () -> monthlyExpenseService.findById(99L));
	}

	@Test
	void findAllShouldRejectMonthWithoutYear() {
		assertThrows(
				IllegalArgumentException.class,
				() -> monthlyExpenseService.findAll(null, null, null, 8));
	}

	@Test
	@SuppressWarnings("unchecked")
	void findAllShouldApplyFilters() {
		MonthlyExpense expense = buildExpense(1L);
		MonthlyExpenseResponse response = buildResponse(1L);

		when(monthlyExpenseRepository.findAll(any(Specification.class))).thenReturn(List.of(expense));
		when(monthlyExpenseMapper.toResponse(expense)).thenReturn(response);

		List<MonthlyExpenseResponse> result = monthlyExpenseService.findAll(
				ExpenseCategory.ENERGY,
				PaymentStatus.PENDING,
				2026,
				8);

		assertEquals(1, result.size());
		assertEquals(ExpenseCategory.RENT, result.getFirst().category());
	}

	@Test
	void createRecurringShouldCreateOnePendingExpensePerMonth() {
		RecurringMonthlyExpenseRequest request = new RecurringMonthlyExpenseRequest(
				ExpenseCategory.INTERNET,
				new BigDecimal("120.00"),
				10,
				2026,
				1,
				2026,
				6);

		when(monthlyExpenseRepository.saveAll(anyList())).thenAnswer(invocation -> {
			List<MonthlyExpense> expenses = invocation.getArgument(0);
			long id = 1;
			for (MonthlyExpense expense : expenses) {
				expense.setId(id++);
			}
			return expenses;
		});
		when(monthlyExpenseMapper.toResponse(any(MonthlyExpense.class))).thenAnswer(invocation -> {
			MonthlyExpense expense = invocation.getArgument(0);
			return toResponse(expense);
		});

		List<MonthlyExpenseResponse> result = monthlyExpenseService.createRecurring(request);

		assertEquals(6, result.size());
		assertTrue(result.stream().allMatch(item -> item.paymentStatus() == PaymentStatus.PENDING));
		assertEquals(LocalDate.of(2026, 1, 10), result.getFirst().dueDate());
		assertEquals(LocalDate.of(2026, 6, 10), result.getLast().dueDate());
		UUID groupId = result.getFirst().recurrenceGroupId();
		assertNotNull(groupId);
		assertTrue(result.stream().allMatch(item -> groupId.equals(item.recurrenceGroupId())));
	}

	@Test
	void createRecurringForWholeYearShouldCreateTwelveMonths() {
		RecurringMonthlyExpenseRequest request = new RecurringMonthlyExpenseRequest(
				ExpenseCategory.RENT,
				new BigDecimal("1500.00"),
				5,
				2026,
				1,
				2026,
				12);

		when(monthlyExpenseRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));
		when(monthlyExpenseMapper.toResponse(any(MonthlyExpense.class))).thenAnswer(invocation ->
				toResponse(invocation.getArgument(0)));

		List<MonthlyExpenseResponse> result = monthlyExpenseService.createRecurring(request);

		assertEquals(12, result.size());
		assertEquals(LocalDate.of(2026, 1, 5), result.getFirst().dueDate());
		assertEquals(LocalDate.of(2026, 12, 5), result.getLast().dueDate());
	}

	@Test
	void createRecurringShouldRejectInvertedPeriod() {
		RecurringMonthlyExpenseRequest request = new RecurringMonthlyExpenseRequest(
				ExpenseCategory.WATER,
				new BigDecimal("80.00"),
				10,
				2026,
				6,
				2026,
				1);

		assertThrows(IllegalArgumentException.class, () -> monthlyExpenseService.createRecurring(request));
	}

	@Test
	void updatePaymentStatusShouldMarkExpensePaid() {
		MonthlyExpense expense = buildExpense(1L);
		when(monthlyExpenseRepository.findByIdAndUserId(1L, USER_ID)).thenReturn(Optional.of(expense));
		when(monthlyExpenseMapper.toResponse(expense)).thenAnswer(invocation -> toResponse(expense));

		MonthlyExpenseResponse result = monthlyExpenseService.updatePaymentStatus(1L, PaymentStatus.PAID);

		assertEquals(PaymentStatus.PAID, expense.getPaymentStatus());
		assertEquals(PaymentStatus.PAID, result.paymentStatus());
	}

	private MonthlyExpenseResponse toResponse(MonthlyExpense expense) {
		return new MonthlyExpenseResponse(
				expense.getId(),
				expense.getDescription(),
				expense.getCategory(),
				expense.getAmount(),
				expense.getDueDate(),
				expense.getPaymentStatus(),
				expense.getRecurrenceGroupId(),
				expense.getRecurringExpenseId(),
				expense.getCreatedAt(),
				expense.getUpdatedAt());
	}

	private MonthlyExpense buildExpense(Long id) {
		MonthlyExpense expense = new MonthlyExpense();
		expense.setId(id);
		expense.setUserId(USER_ID);
		expense.setCategory(ExpenseCategory.RENT);
		expense.setAmount(new BigDecimal("1500.00"));
		expense.setDueDate(LocalDate.of(2026, 8, 10));
		expense.setPaymentStatus(PaymentStatus.PENDING);
		expense.setCreatedAt(Instant.parse("2026-08-10T12:00:00Z"));
		expense.setUpdatedAt(Instant.parse("2026-08-10T12:00:00Z"));
		return expense;
	}

	private MonthlyExpenseResponse buildResponse(Long id) {
		return new MonthlyExpenseResponse(
				id,
				null,
				ExpenseCategory.RENT,
				new BigDecimal("1500.00"),
				LocalDate.of(2026, 8, 10),
				PaymentStatus.PENDING,
				null,
				null,
				Instant.parse("2026-08-10T12:00:00Z"),
				Instant.parse("2026-08-10T12:00:00Z"));
	}
}
